import { useEffect, useState } from 'react'
import { api } from '../api'

export default function AgentsPage() {
  const [list, setList] = useState<any[]>([])
  const [selected, setSelected] = useState<any>(null)
  const [tab, setTab] = useState<'config' | 'eval'>('config')
  const [spec, setSpec] = useState('{}')
  const [testInput, setTestInput] = useState('{\n  "amount": 600000\n}')
  const [testResult, setTestResult] = useState<any>(null)
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null)
  const [form, setForm] = useState({ key: '', name: '', type: 'assess' })

  const [datasets, setDatasets] = useState<any[]>([])
  const [datasetName, setDatasetName] = useState('')
  const [dataset, setDataset] = useState<any>(null)
  const [cases, setCases] = useState<any[]>([])
  const [caseInput, setCaseInput] = useState('{\n  "amount": 600000\n}')
  const [caseExpected, setCaseExpected] = useState('{\n  "riskLevel": "high"\n}')
  const [runs, setRuns] = useState<any[]>([])
  const [runDetail, setRunDetail] = useState<any>(null)

  const load = () => api.agents.list().then(setList).catch((e) => setMsg({ ok: false, text: e.message }))
  useEffect(() => { load() }, [])

  // 深链接：#/agents?key=risk&tab=eval
  useEffect(() => {
    const query = window.location.hash.split('?')[1]
    if (!query) return
    const params = new URLSearchParams(query)
    const key = params.get('key')
    if (!key) return
    open(key).then(() => { if (params.get('tab') === 'eval') setTab('eval') })
  }, [list.length])

  const open = async (key: string) => {
    const d = await api.agents.get(key)
    setSelected(d)
    setSpec(JSON.stringify(d.agent.draftSpec, null, 2))
    setTestResult(null)
    setRunDetail(null)
    setDatasets(await api.evals.datasets(key).catch(() => []))
    setRuns(await api.evals.runs(key).catch(() => []))
  }

  const openDataset = async (ds: any) => {
    setDataset(ds)
    setCases(await api.evals.cases(ds.id))
  }

  const create = async () => {
    try {
      await api.agents.create({ key: form.key, name: form.name || form.key, type: form.type })
      setForm({ key: '', name: '', type: 'assess' })
      await load()
    } catch (e: any) { setMsg({ ok: false, text: e.message }) }
  }

  const runEval = async () => {
    if (!dataset) return
    try {
      const run = await api.evals.run(selected.agent.key, dataset.id)
      setRunDetail(await api.evals.runDetail(run.id))
      setRuns(await api.evals.runs(selected.agent.key))
      const gate = run.gateResult || {}
      setMsg(gate.passed
        ? { ok: true, text: `评测通过：通过率 ${(gate.actualPassRate * 100).toFixed(0)}%，可以发布` }
        : { ok: false, text: `未通过门禁：${gate.reason || '通过率不足'}` })
    } catch (e: any) { setMsg({ ok: false, text: e.message }) }
  }

  const publish = async (waive = false) => {
    try {
      let body: any = {}
      if (waive) {
        const reason = prompt('豁免原因（必填）')
        if (!reason) return
        body = { waive: true, waiveReason: reason }
      }
      const v = await api.agents.publish(selected.agent.key, body)
      setMsg({ ok: true, text: `已发布 v${v.version}（门禁 ${v.gateStatus}）` })
      await open(selected.agent.key)
    } catch (e: any) { setMsg({ ok: false, text: e.message }) }
  }

  return (
    <>
      <h1>Agent 管理</h1>
      <div className="sub">改提示词 → 跑评测 → 过门禁 → 发布。已发布版本不可变，流程发布时钉住。</div>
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
          {!selected && <div className="muted">选择左侧 Agent。</div>}
          {selected && (
            <>
              <div className="row" style={{ justifyContent: 'space-between' }}>
                <h2 style={{ margin: 0 }}>{selected.agent.name}</h2>
                <div className="row">
                  <button className={tab === 'config' ? 'primary small' : 'small'} onClick={() => setTab('config')}>配置</button>
                  <button className={tab === 'eval' ? 'primary small' : 'small'} onClick={() => setTab('eval')}>评测</button>
                </div>
              </div>

              {tab === 'config' && (
                <>
                  <div className="field" style={{ marginTop: 12 }}>
                    <label>配置（提示词 / 模型策略 / 门禁 gate）</label>
                    <textarea style={{ minHeight: 220 }} value={spec} onChange={(e) => setSpec(e.target.value)} />
                  </div>
                  <div className="row">
                    <button onClick={async () => {
                      try {
                        await api.agents.saveDraft(selected.agent.key, { spec: JSON.parse(spec), draftRev: selected.agent.draftRev })
                        setMsg({ ok: true, text: '草稿已保存（评测结果随之失效，需要重跑）' })
                        await load(); await open(selected.agent.key)
                      } catch (e: any) { setMsg({ ok: false, text: e.message }) }
                    }}>保存草稿</button>
                    <button className="primary" onClick={() => publish(false)}>发布版本</button>
                    <button className="ghost" onClick={() => publish(true)}>豁免发布</button>
                  </div>

                  <h2>测试台</h2>
                  <div className="field">
                    <label>输入（JSON）</label>
                    <textarea value={testInput} onChange={(e) => setTestInput(e.target.value)} />
                  </div>
                  <button onClick={async () => {
                    try {
                      setTestResult(await api.agents.test(selected.agent.key, JSON.parse(testInput)))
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

                  <h2>版本</h2>
                  {selected.versions?.map((v: any) => (
                    <div key={v.id} className="row" style={{ justifyContent: 'space-between' }}>
                      <span>v{v.version}</span>
                      <span className={`tag ${v.gateStatus === 'PASSED' ? 'ok' : v.gateStatus === 'WAIVED' ? 'warn' : 'muted'}`}>{v.gateStatus}</span>
                    </div>
                  ))}
                </>
              )}

              {tab === 'eval' && (
                <>
                  <h2 style={{ marginTop: 12 }}>评测集</h2>
                  <div className="row">
                    <input value={datasetName} onChange={(e) => setDatasetName(e.target.value)} placeholder="新评测集名称" style={{ flex: 1 }} />
                    <button onClick={async () => {
                      if (!datasetName) return
                      await api.evals.createDataset(selected.agent.key, datasetName)
                      setDatasetName('')
                      setDatasets(await api.evals.datasets(selected.agent.key))
                    }}>新建</button>
                  </div>
                  <div style={{ marginTop: 8 }}>
                    {datasets.map((d) => (
                      <div key={d.id} className="list-item" onClick={() => openDataset(d)}
                        style={dataset?.id === d.id ? { borderColor: 'var(--accent)' } : {}}>
                        {d.name} <span className="muted">· #{d.id}</span>
                      </div>
                    ))}
                  </div>

                  {dataset && (
                    <>
                      <h2>{dataset.name}</h2>
                      <div className="field"><label>样本输入（JSON）</label><textarea value={caseInput} onChange={(e) => setCaseInput(e.target.value)} /></div>
                      <div className="field"><label>期望输出（JSON，支持 _contains）</label><textarea value={caseExpected} onChange={(e) => setCaseExpected(e.target.value)} /></div>
                      <div className="row">
                        <button onClick={async () => {
                          try {
                            await api.evals.addCase(dataset.id, { input: JSON.parse(caseInput), expected: JSON.parse(caseExpected) })
                            setCases(await api.evals.cases(dataset.id))
                          } catch (e: any) { setMsg({ ok: false, text: e.message }) }
                        }}>添加样本</button>
                        <button className="primary" onClick={runEval}>运行评测</button>
                      </div>
                      <div className="muted" style={{ marginTop: 8 }}>样本 {cases.length} 条</div>
                      <table>
                        <thead><tr><th>输入</th><th>期望</th></tr></thead>
                        <tbody>
                          {cases.map((c) => (
                            <tr key={c.id}>
                              <td><code>{JSON.stringify(c.inputJson)}</code></td>
                              <td><code>{JSON.stringify(c.expectedJson)}</code></td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </>
                  )}

                  <h2>最近评测</h2>
                  {runs.map((r) => (
                    <div key={r.id} className="list-item" onClick={async () => setRunDetail(await api.evals.runDetail(r.id))}>
                      #{r.id} · 通过率 {(r.metrics?.passRate * 100).toFixed(0)}% ·
                      <span className={`tag ${r.gateResult?.passed ? 'ok' : 'bad'}`} style={{ marginLeft: 6 }}>
                        {r.gateResult?.passed ? '门禁通过' : '未通过'}
                      </span>
                    </div>
                  ))}
                  {runs.length === 0 && <div className="muted">还没有评测记录</div>}

                  {runDetail && (
                    <>
                      <h2>逐样本结果</h2>
                      <div className="row" style={{ marginBottom: 6 }}>
                        <span className="tag ai">通过率 {(runDetail.run.metrics?.passRate * 100).toFixed(0)}%</span>
                        <span className="tag muted">平均耗时 {runDetail.run.metrics?.avgLatencyMs} ms</span>
                      </div>
                      <table>
                        <thead><tr><th>#</th><th>结果</th><th>输出</th><th>失败字段</th></tr></thead>
                        <tbody>
                          {runDetail.results.map((r: any) => (
                            <tr key={r.id}>
                              <td>{r.caseId}</td>
                              <td>{r.passed ? <span className="tag ok">通过</span> : <span className="tag bad">失败</span>}</td>
                              <td><code>{JSON.stringify(r.outputJson)}</code></td>
                              <td className="muted">{r.scores?.failed || r.error || '—'}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </>
                  )}
                </>
              )}
            </>
          )}
        </div>
      </div>
    </>
  )
}
