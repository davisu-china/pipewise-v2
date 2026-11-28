import { NavLink, Route, Routes, useLocation } from 'react-router-dom'
import DefinitionsPage from './pages/DefinitionsPage'
import DesignerPage from './pages/DesignerPage'
import InstancesPage from './pages/InstancesPage'
import InstanceDetailPage from './pages/InstanceDetailPage'
import TasksPage from './pages/TasksPage'
import TaskDetailPage from './pages/TaskDetailPage'
import AgentsPage from './pages/AgentsPage'
import OpsPage from './pages/OpsPage'
import LoginPage from './pages/LoginPage'
import KnowledgePage from './pages/KnowledgePage'
import { clearToken, currentUser, displayName, setUser, token } from './api'
import { useState } from 'react'

const nav = [
  { to: '/definitions', label: '流程定义' },
  { to: '/instances', label: '流程实例' },
  { to: '/tasks', label: '我的待办' },
  { to: '/agents', label: 'Agent 管理' },
  { to: '/kb', label: '知识库' },
  { to: '/ops', label: '运维' },
]

export default function App() {
  const [user, setUserName] = useState(currentUser())
  const location = useLocation()

  if (!token()) {
    return <Routes><Route path="*" element={<LoginPage />} /></Routes>
  }

  return (
    <div className="shell">
      <aside className="side">
        <div className="brand">
          <div className="logo">PW</div>
          <div>
            <div className="brand-name">PipeWise</div>
            <div className="brand-sub">AI 流程引擎 · v0.1</div>
          </div>
        </div>
        <nav>
          {nav.map((item) => (
            <NavLink key={item.to} to={item.to} className={({ isActive }) => (isActive ? 'active' : '')}>
              {item.label}
            </NavLink>
          ))}
        </nav>
        <div className="side-foot">
          <label>当前用户 {displayName() ? `· ${displayName()}` : ''}</label>
          <input
            value={user}
            onChange={(e) => {
              setUserName(e.target.value)
              setUser(e.target.value || 'admin')
            }}
          />
          <button
            className="ghost small"
            onClick={() => {
              clearToken()
              window.location.hash = '#/login'
              window.location.reload()
            }}
          >
            退出登录
          </button>
        </div>
      </aside>
      <main className="main">
        <Routes>
          <Route path="/" element={<DefinitionsPage />} />
          <Route path="/definitions" element={<DefinitionsPage />} />
          <Route path="/definitions/:key" element={<DesignerPage />} />
          <Route path="/instances" element={<InstancesPage />} />
          <Route path="/instances/:id" element={<InstanceDetailPage />} />
          <Route path="/tasks" element={<TasksPage />} />
          <Route path="/tasks/:id" element={<TaskDetailPage />} />
          <Route path="/agents" element={<AgentsPage />} />
          <Route path="/ops" element={<OpsPage />} />
          <Route path="/kb" element={<KnowledgePage />} />
          <Route path="/login" element={<LoginPage />} />
        </Routes>
        <footer className="foot">
          {location.pathname} · PipeWise v0.1 · 演示环境
        </footer>
      </main>
    </div>
  )
}
