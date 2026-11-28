import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { api } from '../api'

export default function DefinitionsPage() {
  const [defs, setDefs] = useState<any[]>([])
  const [key, setKey] = useState('')
  const [name, setName] = useState('')
  const [error, setError] = useState('')
  const nav = useNavigate()

  const load = () => api.definitions.list().then(setDefs).catch((e) => setError(e.message))
  useEffect(() => { load() }, [])

  const create = async () => {
    if (!key.trim()) return
    try {
      await api.definitions.saveDraft(key.trim(), { name: name || key, description: '', schema: null, draftRev: 0 })
      nav(`/definitions/${key.trim()}`)
    } catch (e: any) { setError(e.message) }
  }

  return (
    <>
      <h1>流程定义</h1>
      <div className="sub">定义 → 版本 → 实例。草稿保存后可以校验并发布为不可变版本。</div>
      {error && <div className="error">{error}</div>}

      <div className="panel" style={{ marginBottom: 16 }}>
        <div className="row">
          <div style={{ flex: 2 }}>
            <label>标识（key）</label>
            <input value={key} onChange={(e) => setKey(e.target.value)} placeholder="expense_approval" />
          </div>
          <div style={{ flex: 2 }}>
            <label>名称</label>
            <input value={name} onChange={(e) => setName(e.target.value)} placeholder="费用报销审批" />
          </div>
          <div style={{ alignSelf: 'end' }}>
            <button className="primary" onClick={create}>新建流程</button>
          </div>
        </div>
      </div>

      <div className="panel">
        <table>
          <thead>
            <tr>
              <th>流程</th><th>标识</th><th>默认版本</th><th>草稿修订</th><th>更新时间</th><th></th>
            </tr>
          </thead>
          <tbody>
            {defs.map((d) => (
              <tr key={d.key}>
                <td><Link to={`/definitions/${d.key}`}>{d.name}</Link></td>
                <td className="muted">{d.key}</td>
                <td>{d.defaultVersion ? <span className="tag ok">v{d.defaultVersion}</span> : <span className="tag muted">未发布</span>}</td>
                <td>{d.draftRev}</td>
                <td className="muted">{d.updatedAt?.replace('T', ' ').slice(0, 19)}</td>
                <td><Link to={`/definitions/${d.key}`}>打开设计器 →</Link></td>
              </tr>
            ))}
            {defs.length === 0 && <tr><td colSpan={6} className="muted">还没有流程，先新建一个。</td></tr>}
          </tbody>
        </table>
      </div>
    </>
  )
}
