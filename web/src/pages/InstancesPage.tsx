import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api'

export default function InstancesPage() {
  const [list, setList] = useState<any[]>([])
  const [defs, setDefs] = useState<any[]>([])
  const [form, setForm] = useState({ definitionKey: '', businessKey: '', title: '', variables: '{\n  "amount": 600000\n}' })
  const [error, setError] = useState('')

  const load = () => api.instances.list().then(setList).catch((e) => setError(e.message))
  useEffect(() => {
    load()
    api.definitions.list().then((d) => {
      setDefs(d)
      if (d.length && !form.definitionKey) setForm((f) => ({ ...f, definitionKey: d[0].key }))
    })
  }, [])

  const start = async () => {
    setError('')
    try {
      const variables = form.variables.trim() ? JSON.parse(form.variables) : {}
      const inst = await api.instances.start({
        definitionKey: form.definitionKey,
        businessKey: form.businessKey || undefined,
        title: form.title || undefined,
        initiator: undefined,
        variables,
      })
      await load()
      window.location.hash = `#/instances/${inst.id}`
    } catch (e: any) { setError(e.message) }
  }

  return (
    <>
      <h1>流程实例</h1>
      <div className="sub">实例读的是发布时的快照；Agent 与表单版本也随之钉住。</div>
      {error && <div className="error">{error}</div>}

      <div className="panel" style={{ marginBottom: 16 }}>
        <h2 style={{ marginTop: 0 }}>发起一个实例</h2>
        <div className="row">
          <div style={{ flex: 2 }}>
            <label>流程</label>
            <select value={form.definitionKey} onChange={(e) => setForm({ ...form, definitionKey: e.target.value })}>
              {defs.filter((d) => d.defaultVersion).map((d) => <option key={d.key} value={d.key}>{d.name}（v{d.defaultVersion}）</option>)}
            </select>
          </div>
          <div style={{ flex: 2 }}>
            <label>业务键</label>
            <input value={form.businessKey} onChange={(e) => setForm({ ...form, businessKey: e.target.value })} placeholder="唯一，可留空自动生成" />
          </div>
          <div style={{ flex: 2 }}>
            <label>标题</label>
            <input value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} />
          </div>
        </div>
        <div className="field" style={{ marginTop: 10 }}>
          <label>变量（JSON）</label>
          <textarea value={form.variables} onChange={(e) => setForm({ ...form, variables: e.target.value })} />
        </div>
        <button className="primary" onClick={start} disabled={!form.definitionKey}>发起</button>
      </div>

      <div className="panel">
        <table>
          <thead><tr><th>实例</th><th>流程</th><th>状态</th><th>发起人</th><th>步骤</th><th>创建时间</th></tr></thead>
          <tbody>
            {list.map((i) => (
              <tr key={i.id}>
                <td><Link to={`/instances/${i.id}`}>{i.title || i.id}</Link><div className="muted" style={{ fontSize: 12 }}>{i.id}</div></td>
                <td>{i.definitionKey} · v{i.versionId}</td>
                <td>
                  <span className={`tag ${i.status === 'COMPLETED' ? 'ok' : i.status === 'TERMINATED' ? 'bad' : 'warn'}`}>{i.status}</span>
                  {i.incidentCount > 0 && <span className="tag bad" style={{ marginLeft: 6 }}>事故 {i.incidentCount}</span>}
                </td>
                <td>{i.initiator}</td>
                <td>{i.stepCount}</td>
                <td className="muted">{i.createdAt?.replace('T', ' ').slice(0, 19)}</td>
              </tr>
            ))}
            {list.length === 0 && <tr><td colSpan={6} className="muted">还没有实例。</td></tr>}
          </tbody>
        </table>
      </div>
    </>
  )
}
