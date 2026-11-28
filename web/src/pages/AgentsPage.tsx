import { useEffect, useState } from 'react'
import { api } from '../api'

export default function AgentsPage() {
  const [list, setList] = useState<any[]>([])
  const [selected, setSelected] = useState<any>(null)
  const [spec, setSpec] = useState('{}')
  const [testInput, setTestInput] = useState('{\n  "amount": 600000\n}')
  const [testResult, setTestResult] = useState<any>(null)
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null)
  const [form, setForm] = useState({ key: '', name: '', type: 'assess' })

  const load = () => api.agents.list().then(setList).catch((e) => setMsg({ ok: false, text: e.message }))
  useEffect(() => { load() }, [])

  const open = async (key: string) => {
    const d = await api.agents.get(key)
    setSelected(d)
    setSpec(JSON.stringify(d.agent.draftSpec, null, 2))
    setTestResult(null)
  }

  const create = async () => {
    try {
      await api.agents.create({ key: form.key, name: form.name || form.key, type: form.type })
      setForm({ key: '', name: '', type: 'assess' })
      await load()
    } catch (e: any) { setMsg({ ok: false, text: e.message }) }
  }

  return (
    <>
      <h1>Agent 管理</h1>
      <div className="sub">Agent 是流程里的智能单元；改配置生成新草稿，发布后生成不可变版本。</div>
      {msg && <div className={msg.ok ? 'okbox' : 'error'} style={{ marginBottom: 12 }}>{msg.text}</div>}

      <div className="panel" style={{ marginBottom: 16 }}>
        <div className="row">
          <div style={{ flex: 2 }}><label>标识</label><input value={form.key} onChange={(e) => setForm({ ...form, key: e.target.value })} placeholder="contract_risk" /></div>
          <div style={{ flex: 2 }}><label>名称</label><input value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} /></div>
          <div style={{ flex: 1 }}><label>类型</label>
            <select value={form.type} onChange={(e) => setForm({ ...form, type: e.target.value })}>
              <option value="assess">评估</option><option value="extract">抽取</option>
              <option value="classify">分类</option><option value="generate">生成</option>
            </select>
          </div>
          <div style={{ alignSelf: 'end' }}><button className="primary" onClick={create}>新建 Agent</button></div>
        </div>
      </div>

      <div className="grid2">
        <div className="panel">
          <table>
            <thead><tr><th>Agent</th><th>类型</th><th>草稿修订</th></tr></thead>
            <tbody>
              {list.map((a) => (
                <tr key={a.key} style={{ cursor: 'pointer' }} onClick={() => open(a.key)}>
                  <td>{a.name}<div className="muted" style={{ fontSize: 12 }}>{a.key}</div></td>
                  <td>{a.type}</td><td>{a.draftRev}</td>
                </tr>
              ))}
              {list.length === 0 && <tr><td colSpan={3} className="muted">还没有 Agent</td></tr>}
            </tbody>
          </table>
        </div>

        <div className="panel">
          {!selected && <div className="muted">选择左侧 Agent 查看草稿并测试。</div>}
          {selected && (
            <>
              <h2 style={{ marginTop: 0 }}>{selected.agent.name}</h2>
              <div className="field">
                <label>配置（提示词 / 模型策略 / 置信度）</label>
                <textarea style={{ minHeight: 220 }} value={spec} onChange={(e) => setSpec(e.target.value)} />
              </div>
              <div className="row">
                <button onClick={async () => {
                  try {
                    const s = JSON.parse(spec)
                    await api.agents.saveDraft(selected.agent.key, { spec: s, draftRev: selected.agent.draftRev })
                    setMsg({ ok: true, text: '草稿已保存' })
                    await load(); await open(selected.agent.key)
                  } catch (e: any) { setMsg({ ok: false, text: e.message }) }
                }}>保存草稿</button>
                <button className="primary" onClick={async () => {
                  try {
                    const v = await api.agents.publish(selected.agent.key)
                    setMsg({ ok: true, text: `已发布 v${v.version}` })
                    await open(selected.agent.key)
                  } catch (e: any) { setMsg({ ok: false, text: e.message }) }
                }}>发布版本</button>
              </div>

              <h2>测试台</h2>
              <div className="field">
                <label>输入（JSON）</label>
                <textarea value={testInput} onChange={(e) => setTestInput(e.target.value)} />
              </div>
              <button onClick={async () => {
                try {
                  const r = await api.agents.test(selected.agent.key, JSON.parse(testInput))
                  setTestResult(r)
                } catch (e: any) { setMsg({ ok: false, text: e.message }) }
              }}>运行</button>
              {testResult && (
                <div style={{ marginTop: 10 }}>
                  <div className="row" style={{ marginBottom: 6 }}>
                    <span className="tag ai">置信度 {Number(testResult.confidence).toFixed(2)}</span>
                    <span className="tag muted">{testResult.latencyMs} ms</span>
                    {testResult.errorCode && <span className="tag bad">{testResult.errorCode}</span>}
                  </div>
                  <pre>{JSON.stringify(testResult.output, null, 2)}</pre>
                </div>
              )}
            </>
          )}
        </div>
      </div>
    </>
  )
}
