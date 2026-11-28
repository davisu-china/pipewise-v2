import { useEffect, useState } from 'react'
import { api } from '../api'

export default function OpsPage() {
  const [stats, setStats] = useState<any>(null)
  const [incidents, setIncidents] = useState<any[]>([])
  useEffect(() => {
    api.ops.stats().then(setStats).catch(() => {})
    api.ops.incidents().then(setIncidents).catch(() => {})
  }, [])

  return (
    <>
      <h1>运维</h1>
      <div className="sub">任何无法自动推进的情况都会变成事故记录，而不是静默卡住。</div>
      <div className="grid3" style={{ marginBottom: 16 }}>
        <div className="panel"><div className="muted">待处理作业</div><div className="kpi">{stats?.pendingJobs ?? '—'}</div></div>
        <div className="panel"><div className="muted">死信作业</div><div className="kpi">{stats?.deadJobs ?? '—'}</div></div>
        <div className="panel"><div className="muted">未处置事故</div><div className="kpi">{stats?.openIncidents ?? '—'}</div></div>
      </div>
      <div className="panel">
        <h2 style={{ marginTop: 0 }}>事故</h2>
        <table>
          <thead><tr><th>类型</th><th>实例</th><th>详情</th><th>时间</th></tr></thead>
          <tbody>
            {incidents.map((i) => (
              <tr key={i.id}>
                <td><span className="tag bad">{i.type}</span></td>
                <td className="muted">{i.instanceId}</td>
                <td><pre style={{ maxWidth: 420 }}>{JSON.stringify(i.detail)}</pre></td>
                <td className="muted">{i.createdAt?.replace('T', ' ').slice(0, 19)}</td>
              </tr>
            ))}
            {incidents.length === 0 && <tr><td colSpan={4} className="muted">没有未处置的事故。</td></tr>}
          </tbody>
        </table>
      </div>
    </>
  )
}
