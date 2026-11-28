import { useMemo, useState } from 'react'

type Field = {
  key: string
  type: string
  label?: string
  required?: boolean
  readonly?: boolean
  options?: string[]
  maxRows?: number
  columns?: Field[]
  expr?: string
}

export default function FormRenderer(props: {
  fields: Field[]
  value: Record<string, any>
  onChange: (next: Record<string, any>) => void
  disabled?: boolean
}) {
  const { fields, value, onChange, disabled } = props
  const [subformDraft, setSubformDraft] = useState<Record<string, any[]>>({})

  const set = (k: string, v: any) => onChange({ ...value, [k]: v })

  const renderField = (f: Field) => {
    const v = value[f.key]
    const ro = disabled || f.readonly
    const label = (
      <label>
        {f.label || f.key}
        {f.required && <span style={{ color: '#b42318' }}> *</span>}
        {f.readonly && <span className="muted"> · 只读</span>}
      </label>
    )

    switch (f.type) {
      case 'static':
        return <div key={f.key} className="field"><div className="muted">{f.label}</div></div>
      case 'computed':
        return (
          <div key={f.key} className="field">
            {label}
            <input value={v ?? ''} disabled placeholder="提交后由服务端计算" />
          </div>
        )
      case 'textarea':
        return <div key={f.key} className="field">{label}
          <textarea value={v ?? ''} disabled={ro} onChange={(e) => set(f.key, e.target.value)} /></div>
      case 'number':
      case 'money':
        return <div key={f.key} className="field">{label}
          <input type="number" value={v ?? ''} disabled={ro} onChange={(e) => set(f.key, e.target.value === '' ? null : Number(e.target.value))} /></div>
      case 'date':
        return <div key={f.key} className="field">{label}
          <input type="date" value={v ?? ''} disabled={ro} onChange={(e) => set(f.key, e.target.value)} /></div>
      case 'switch':
        return <div key={f.key} className="field">{label}
          <input type="checkbox" style={{ width: 'auto' }} checked={!!v} disabled={ro} onChange={(e) => set(f.key, e.target.checked)} /></div>
      case 'select':
        return <div key={f.key} className="field">{label}
          <select value={v ?? ''} disabled={ro} onChange={(e) => set(f.key, e.target.value)}>
            <option value="">请选择</option>
            {(f.options || []).map((o) => <option key={o}>{o}</option>)}
          </select></div>
      case 'subform': {
        const rows: any[] = Array.isArray(v) ? v : []
        const isDraft = subformDraft[f.key]
        const current = isDraft ? rows : rows
        return (
          <div key={f.key} className="field">
            {label}
            <div className="panel" style={{ padding: 10, background: '#fafafa' }}>
              {current.map((row, idx) => (
                <div key={idx} className="row" style={{ alignItems: 'flex-end', marginBottom: 6 }}>
                  {current.length > 1 && <span className="muted" style={{ width: 22 }}>{idx + 1}</span>}
                  {(f.columns || []).map((c) => (
                    <div key={c.key} style={{ flex: 1 }}>
                      <label>{c.label || c.key}{c.required && ' *'}</label>
                      <input value={row[c.key] ?? ''} disabled={ro} onChange={(e) => {
                        const next = current.map((r, i) => i === idx ? { ...r, [c.key]: e.target.value } : r)
                        set(f.key, next)
                      }} />
                    </div>
                  ))}
                  <button className="small ghost" disabled={ro} onClick={() => set(f.key, current.filter((_, i) => i !== idx))}>删除</button>
                </div>
              ))}
              <button className="small" disabled={ro || current.length >= (f.maxRows || 200)}
                onClick={() => {
                  const row: any = { rowId: `r${Date.now().toString(36)}` }
                  ;(f.columns || []).forEach((c) => { row[c.key] = '' })
                  set(f.key, [...current, row])
                }}>+ 增加一行（上限 {f.maxRows || 200}）</button>
            </div>
          </div>
        )
      }
      default:
        return <div key={f.key} className="field">{label}
          <input value={v ?? ''} disabled={ro} onChange={(e) => set(f.key, e.target.value)} /></div>
    }
  }

  const visible = useMemo(() => fields.filter((f) => f.type !== 'static' || true), [fields])
  return <div>{visible.map(renderField)}</div>
}
