import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api'

export default function TasksPage() {
  const [list, setList] = useState<any[]>([])
  const [status, setStatus] = useState('CREATED')
  const [error, setError] = useState('')

  const load = () => api.tasks.list(status ? { status } : {}).then(setList).catch((e) => setError(e.message))
  useEffect(() => { load() }, [status])

  return (
    <>
      <h1>我的待办</h1>
      <div className="sub">审批、填写与 AI 复核任务都在这里。同一任务并发提交只有一次生效。</div>
      {error && <div className="error">{error}</div>}
      <div className="row" style={{ marginBottom: 14 }}>
        {['CREATED', 'COMPLETED', 'PENDING', ''].map((s) => (
          <button key={s || 'ALL'} className={status === s ? 'primary' : ''} onClick={() => setStatus(s)}>
            {s === 'CREATED' ? '待处理' : s === 'COMPLETED' ? '已处理' : s === 'PENDING' ? '未激活' : '全部'}
          </button>
        ))}
      </div>
      <div className="panel">
        <table>
          <thead><tr><th>任务</th><th>类型</th><th>处理人</th><th>状态</th><th>结论</th><th>创建时间</th></tr></thead>
          <tbody>
            {list.map((t) => (
              <tr key={t.id}>
                <td><Link to={`/tasks/${t.id}`}>{t.title}</Link></td>
                <td>{t.taskKind === 'AI_REVIEW' ? <span className="tag ai">AI 复核</span> : t.taskKind === 'FORM' ? <span className="tag muted">填写</span> : <span className="tag muted">审批</span>}</td>
                <td>{t.assignee}</td>
                <td><span className={`tag ${t.status === 'CREATED' ? 'warn' : t.status === 'COMPLETED' ? 'ok' : 'muted'}`}>{t.status}</span></td>
                <td>{t.verdict || t.review || '—'}</td>
                <td className="muted">{t.createdAt?.replace('T', ' ').slice(0, 19)}</td>
              </tr>
            ))}
            {list.length === 0 && <tr><td colSpan={6} className="muted">没有任务。</td></tr>}
          </tbody>
        </table>
      </div>
    </>
  )
}
