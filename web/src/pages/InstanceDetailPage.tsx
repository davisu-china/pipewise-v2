import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api'

export default function InstanceDetailPage() {
  const { id = '' } = useParams()
  const [data, setData] = useState<any>(null)
  const [error, setError] = useState('')

  const load = () => api.instances.get(id).then(setData).catch((e) => setError(e.message))
  useEffect(() => { load() }, [id])

  if (error) return <div className="error">{error}</div>
  if (!data) return <div className="muted">加载中…</div>

  const inst = data.instance
  const nodes = [...(data.nodes || [])].reverse()

  return (
    <>
      <div className="row" style={{ justifyContent: 'space-between' }}>
        <div>
          <h1>{inst.title || inst.id}</h1>
          <div className="sub">{inst.definitionKey} · {inst.businessKey} · 发起人 {inst.initiator}</div>
        </div>
        <div className="row">
          <span className={`tag ${inst.status === 'COMPLETED' ? 'ok' : inst.status === 'TERMINATED' ? 'bad' : 'warn'}`}>{inst.status}</span>
          {inst.status === 'RUNNING' && (
            <button className="danger" onClick={async () => {
              if (!confirm('确认终止该实例？')) return
              await api.instances.terminate(inst.id, '手动终止')
              load()
            }}>终止</button>
          )}
          <Link to="/instances">← 返回</Link>
        </div>
      </div>

      <div className="grid3" style={{ marginBottom: 16 }}>
        <div className="panel"><div className="muted">步骤</div><div className="kpi">{inst.stepCount}</div></div>
        <div className="panel"><div className="muted">轮次</div><div className="kpi">{inst.round}</div></div>
        <div className="panel"><div className="muted">未处置事故</div><div className="kpi">{inst.incidentCount}</div></div>
      </div>

      <div className="grid2">
        <div className="panel">
          <h2 style={{ marginTop: 0 }}>时间线</h2>
          <div className="timeline">
            {nodes.map((n: any) => (
              <div className="tl-item" key={n.id}>
                <div className="tl-dot" style={{ background: n.status === 'WAITING' ? '#a16207' : n.status === 'COMPLETED' ? '#147a4a' : '#2f5bd8' }} />
                <div className="tl-body">
                  <div className="row" style={{ justifyContent: 'space-between' }}>
                    <b>{n.nodeId}</b>
                    <span className={`tag ${n.status === 'COMPLETED' ? 'ok' : n.status === 'WAITING' ? 'warn' : 'muted'}`}>
                      {n.status}{n.waitKind ? ` · ${n.waitKind}` : ''}
                    </span>
                  </div>
                  <div className="muted" style={{ fontSize: 12.5 }}>
                    {n.nodeType} {n.outcome ? `· 结局 ${n.outcome}` : ''} {n.reasonCode ? `· ${n.reasonCode}` : ''}
                    {n.endedAt ? ` · ${n.startedAt?.slice(11, 19)} → ${n.endedAt?.slice(11, 19)}` : ''}
                  </div>
                </div>
              </div>
            ))}
            {nodes.length === 0 && <div className="muted">还没有节点记录</div>}
          </div>
        </div>
        <div>
          <div className="panel" style={{ marginBottom: 16 }}>
            <h2 style={{ marginTop: 0 }}>变量</h2>
            <pre>{JSON.stringify(data.variables, null, 2)}</pre>
          </div>
          <div className="panel">
            <h2 style={{ marginTop: 0 }}>任务</h2>
            <table>
              <thead><tr><th>任务</th><th>处理人</th><th>状态</th><th>结论</th></tr></thead>
              <tbody>
                {(data.tasks || []).map((t: any) => (
                  <tr key={t.id}>
                    <td><Link to={`/tasks/${t.id}`}>#{t.id} {t.nodeId}</Link></td>
                    <td>{t.assignee}</td>
                    <td>{t.status}</td>
                    <td>{t.verdict || t.review || '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </>
  )
}
