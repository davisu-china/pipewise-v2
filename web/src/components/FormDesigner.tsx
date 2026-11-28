import { useState } from 'react'

export type FormField = {
  key: string
  type: string
  label?: string
  required?: boolean
  options?: string[]
  maxRows?: number
  columns?: FormField[]
  expr?: string
}

export type FormSchema = {
  fields: FormField[]
  rules?: any[]
  permissions?: Record<string, string>
}

const TYPES = ['text', 'textarea', 'number', 'money', 'date', 'select', 'switch', 'subform', 'computed', 'static']
const PERMS = ['EDIT', 'EDIT_REQUIRED', 'READONLY', 'HIDDEN']

/** 表单设计器：字段、子表单列、联动规则、节点字段权限（15.1.9） */
export default function FormDesigner(props: {
  value: FormSchema
  onChange: (next: FormSchema) => void
  onClose: () => void
}) {
  const [fields, setFields] = useState<FormField[]>(props.value?.fields || [])
  const [rulesText, setRulesText] = useState(JSON.stringify(props.value?.rules || [], null, 2))
  const [permissions, setPermissions] = useState<Record<string, string>>(props.value?.permissions || {})
  const [error, setError] = useState('')

  const update = (idx: number, patch: Partial<FormField>) => {
    setFields((fs) => fs.map((f, i) => (i === idx ? { ...f, ...patch } : f)))
  }

  const save = () => {
    let rules: any[] = []
    try { rules = rulesText.trim() ? JSON.parse(rulesText) : [] } catch { setError('联动规则不是合法 JSON'); return }
    const clean = fields.filter((f) => f.key?.trim())
    props.onChange({ fields: clean, rules, permissions })
    props.onClose()
  }

  return (
    <div style={{
      position: 'fixed', inset: 0, background: 'rgba(15,17,21,.45)', display: 'grid',
      placeItems: 'center', zIndex: 50,
    }}>
      <div className="panel" style={{ width: 900, maxHeight: '86vh', overflow: 'auto' }}>
        <div className="row" style={{ justifyContent: 'space-between' }}>
          <h2 style={{ margin: 0 }}>表单设计器</h2>
          <button className="ghost small" onClick={props.onClose}>关闭</button>
        </div>
        {error && <div className="error" style={{ marginTop: 10 }}>{error}</div>}

        <table style={{ marginTop: 12 }}>
          <thead>
            <tr><th>字段 key</th><th>标签</th><th>类型</th><th>必填</th><th>本节点权限</th><th></th></tr>
          </thead>
          <tbody>
            {fields.map((f, i) => (
              <tr key={i}>
                <td><input value={f.key || ''} onChange={(e) => update(i, { key: e.target.value })} /></td>
                <td><input value={f.label || ''} onChange={(e) => update(i, { label: e.target.value })} /></td>
                <td>
                  <select value={f.type} onChange={(e) => update(i, { type: e.target.value })}>
                    {TYPES.map((t) => <option key={t}>{t}</option>)}
                  </select>
                </td>
                <td><input type="checkbox" style={{ width: 'auto' }} checked={!!f.required}
                  onChange={(e) => update(i, { required: e.target.checked })} /></td>
                <td>
                  <select value={permissions[f.key] || 'EDIT'}
                    onChange={(e) => setPermissions({ ...permissions, [f.key]: e.target.value })}>
                    {PERMS.map((p) => <option key={p}>{p}</option>)}
                  </select>
                </td>
                <td><button className="danger small" onClick={() => setFields(fields.filter((_, j) => j !== i))}>删除</button></td>
              </tr>
            ))}
          </tbody>
        </table>
        <button className="small" style={{ marginTop: 8 }}
          onClick={() => setFields([...fields, { key: `field_${fields.length + 1}`, type: 'text', label: '新字段' }])}>
          + 添加字段
        </button>

        {fields.some((f) => f.type === 'subform' || f.type === 'computed') && (
          <div className="panel" style={{ marginTop: 14, background: '#fafafa' }}>
            <div className="muted" style={{ marginBottom: 8 }}>子表单列 / 计算表达式（逐字段配置）</div>
            {fields.map((f, i) => f.type === 'subform' || f.type === 'computed' ? (
              <div key={i} className="field">
                <label>{f.key} · {f.type}</label>
                {f.type === 'computed' ? (
                  <input value={f.expr || ''} placeholder="data.amount * 0.06"
                    onChange={(e) => update(i, { expr: e.target.value })} />
                ) : (
                  <textarea style={{ minHeight: 60 }} value={JSON.stringify(f.columns || [], null, 2)}
                    onChange={(e) => {
                      try { update(i, { columns: JSON.parse(e.target.value) }) } catch { /* 允许输入中 */ }
                    }} />
                )}
              </div>
            ) : null)}
          </div>
        )}

        <div className="field" style={{ marginTop: 14 }}>
          <label>联动规则（JSON）：target / when / do.required / do.visible</label>
          <textarea style={{ minHeight: 100 }} value={rulesText} onChange={(e) => setRulesText(e.target.value)} />
        </div>

        <div className="row">
          <button className="primary" onClick={save}>保存表单定义</button>
          <span className="muted">保存后仍需保存流程草稿并发布版本。</span>
        </div>
      </div>
    </div>
  )
}
