import { useState } from 'react'
import { api, setToken, setUser } from '../api'

export default function LoginPage() {
  const [username, setUsername] = useState('admin')
  const [password, setPassword] = useState('admin123')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const submit = async () => {
    setBusy(true); setError('')
    try {
      const r = await api.auth.login(username, password)
      setToken(r.token)
      setUser(r.username)
      localStorage.setItem('pw_display', r.displayName)
      window.location.hash = '#/definitions'
      window.location.reload()
    } catch (e: any) {
      setError(e.message)
    } finally { setBusy(false) }
  }

  return (
    <div style={{ minHeight: '100vh', display: 'grid', placeItems: 'center', background: 'var(--bg)' }}>
      <div className="panel" style={{ width: 360 }}>
        <div className="row" style={{ gap: 10, marginBottom: 18 }}>
          <div className="logo">PW</div>
          <div>
            <div className="brand-name">PipeWise</div>
            <div className="brand-sub">AI 流程引擎 · 登录</div>
          </div>
        </div>
        {error && <div className="error" style={{ marginBottom: 12 }}>{error}</div>}
        <div className="field"><label>用户名</label>
          <input value={username} onChange={(e) => setUsername(e.target.value)} autoFocus /></div>
        <div className="field"><label>密码</label>
          <input type="password" value={password} onChange={(e) => setPassword(e.target.value)}
            onKeyDown={(e) => e.key === 'Enter' && submit()} /></div>
        <button className="primary" style={{ width: '100%' }} disabled={busy} onClick={submit}>
          {busy ? '登录中…' : '登录'}
        </button>
        <div className="muted" style={{ marginTop: 12, fontSize: 12.5 }}>
          演示账号：admin / admin123（管理员）、designer / designer123（设计者）、approver / approver123（审批人）
        </div>
      </div>
    </div>
  )
}
