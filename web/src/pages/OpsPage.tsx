import { useEffect, useState } from 'react'
import { api } from '../api'

export default function OpsPage() {
  const [stats, setStats] = useState<any>(null)
  const [incidents, setIncidents] = useState<any[]>([])
  const [hooks, setHooks] = useState<any[]>([])
  const [deliveries, setDeliveries] = useState<any[]>([])
  const [events, setEvents] = useState<any>(null)
  const [url, setUrl] = useState('')
  const [secret, setSecret] = useState('')
  const [msg, setMsg] = useState('')

  const load = () => {
    api.ops.stats().then(setStats).catch(() => {})
    api.ops.incidents().then(setIncidents).catch(() => {})
    api.webhooks.list().then(setHooks).catch(() => {})
    api.webhooks.deliveries().then(setDeliveries).catch(() => {})
    api.webhooks.events().then(setEvents).catch(() => {})
  }
  useEffect(() => { load() }, [])

  return (
    <>
      <h1>运维</h1>
      <div className="sub">任何无法自动推进的情况都会变成事故；每个领域事件都会进发件箱，签名的 Webhook 至少投递一次。</div>
      {msg && <div className="error" style={{ marginBottom: 12 }}>{msg}</div>}

      <div className="grid3" style={{ marginBottom: 16 }}>
        <div className="panel"><div className="muted">待处理作业</div><div className="kpi">{stats?.pendingJobs ?? '—'}</div></div>
        <div className="panel"><div className="muted">死信作业</div><div className="kpi">{stats?.deadJobs ?? '—'}</div></div>
        <div className="panel"><div className="muted">未处置事故</div><div className="kpi">{stats?.openIncidents ?? '—'}</div></div>
      </div>

      <div className="panel" style={{ marginBottom: 16 }}>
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

      <div className="grid2">
        <div className="panel">
          <h2 style={{ marginTop: 0 }}>Webhook 订阅</h2>
          <div className="row">
            <input style={{ flex: 2 }} value={url} onChange={(e) => setUrl(e.target.value)} placeholder="https://example.com/hooks/pipewise" />
            <input style={{ flex: 1 }} value={secret} onChange={(e) => setSecret(e.target.value)} placeholder="签名密钥" />
            <button onClick={async () => {
              try {
                await api.webhooks.create({ url, secret })
                setUrl(''); setSecret(''); setMsg(''); load()
              } catch (e: any) { setMsg(e.message) }
            }}>添加</button>
          </div>
          <div className="muted" style={{ marginTop: 6 }}>请求头带 X-PipeWise-Signature = HMAC-SHA256(secret, timestamp + "." + body)</div>
          <table style={{ marginTop: 10 }}>
            <thead><tr><th>地址</th><th>事件</th><th></th></tr></thead>
            <tbody>
              {hooks.map((h) => (
                <tr key={h.id}>
                  <td style={{ wordBreak: 'break-all' }}>{h.url}</td>
                  <td>{!h.eventTypes || h.eventTypes.length === 0 ? '全部' : h.eventTypes.join(', ')}</td>
                  <td><button className="danger small" onClick={async () => { await api.webhooks.remove(h.id); load() }}>删除</button></td>
                </tr>
              ))}
              {hooks.length === 0 && <tr><td colSpan={3} className="muted">还没有订阅</td></tr>}
            </tbody>
          </table>
        </div>

        <div className="panel">
          <h2 style={{ marginTop: 0 }}>发件箱与投递</h2>
          <div className="row" style={{ marginBottom: 8 }}>
            <span className="tag muted">待投递事件 {events?.pending ?? 0}</span>
            <button className="small ghost" onClick={load}>刷新</button>
          </div>
          <table>
            <thead><tr><th>事件</th><th>状态</th><th>尝试</th><th>时间</th></tr></thead>
            <tbody>
              {(events?.recent || []).map((e: any) => (
                <tr key={e.id}>
                  <td>{e.eventType}</td>
                  <td><span className={`tag ${e.status === 'DONE' ? 'ok' : e.status === 'DEAD' ? 'bad' : 'warn'}`}>{e.status}</span></td>
                  <td>{e.attempts}</td>
                  <td className="muted">{e.createdAt?.replace('T', ' ').slice(0, 19)}</td>
                </tr>
              ))}
              {(events?.recent || []).length === 0 && <tr><td colSpan={4} className="muted">还没有事件</td></tr>}
            </tbody>
          </table>
          <h2>投递记录</h2>
          <table>
            <thead><tr><th>状态</th><th>地址</th><th>尝试</th></tr></thead>
            <tbody>
              {deliveries.map((d) => (
                <tr key={d.id}>
                  <td><span className={`tag ${d.status === 'SUCCEEDED' ? 'ok' : 'bad'}`}>{d.status}</span></td>
                  <td style={{ wordBreak: 'break-all' }}>{d.url}</td>
                  <td>{d.attempts}</td>
                </tr>
              ))}
              {deliveries.length === 0 && <tr><td colSpan={3} className="muted">还没有投递</td></tr>}
            </tbody>
          </table>
        </div>
      </div>
    </>
  )
}
