import { useEffect, useState } from 'react'
import { api } from '../api'

export default function KnowledgePage() {
  const [list, setList] = useState<any[]>([])
  const [selected, setSelected] = useState<any>(null)
  const [docs, setDocs] = useState<any[]>([])
  const [form, setForm] = useState({ key: '', name: '' })
  const [doc, setDoc] = useState({ title: '', content: '' })
  const [query, setQuery] = useState('付款周期 违约')
  const [hits, setHits] = useState<any[]>([])
  const [msg, setMsg] = useState('')

  const load = () => api.kb.list().then(setList).catch((e) => setMsg(e.message))
  useEffect(() => { load() }, [])

  const open = async (kb: any) => {
    setSelected(kb); setHits([])
    setDocs(await api.kb.documents(kb.key).catch(() => []))
  }

  return (
    <>
      <h1>知识库</h1>
      <div className="sub">按段落切分、bigram 关键词召回。Agent 可以绑定知识库，检索片段会作为数据块进入提示词。</div>
      {msg && <div className="error" style={{ marginBottom: 12 }}>{msg}</div>}

      <div className="panel" style={{ marginBottom: 16 }}>
        <div className="row">
          <div style={{ flex: 2 }}><label>标识</label>
            <input value={form.key} onChange={(e) => setForm({ ...form, key: e.target.value })} placeholder="contract_policy" /></div>
          <div style={{ flex: 2 }}><label>名称</label>
            <input value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} placeholder="合同管理办法" /></div>
          <div style={{ alignSelf: 'end' }}>
            <button className="primary" onClick={async () => {
              try { await api.kb.create(form); setForm({ key: '', name: '' }); load() }
              catch (e: any) { setMsg(e.message) }
            }}>新建知识库</button>
          </div>
        </div>
      </div>

      <div className="grid2">
        <div className="panel">
          <h2 style={{ marginTop: 0 }}>知识库</h2>
          {list.map((kb) => (
            <div key={kb.id} className="list-item" onClick={() => open(kb)}
              style={selected?.key === kb.key ? { borderColor: 'var(--accent)' } : {}}>
              {kb.name}<div className="muted" style={{ fontSize: 12 }}>{kb.key}</div>
            </div>
          ))}
          {list.length === 0 && <div className="muted">还没有知识库</div>}
        </div>

        <div className="panel">
          {!selected && <div className="muted">选择一个知识库。</div>}
          {selected && (
            <>
              <h2 style={{ marginTop: 0 }}>{selected.name}</h2>
              <div className="field"><label>文档标题</label>
                <input value={doc.title} onChange={(e) => setDoc({ ...doc, title: e.target.value })} /></div>
              <div className="field"><label>正文（按空行分段，单段约 480 字切成一块）</label>
                <textarea style={{ minHeight: 120 }} value={doc.content} onChange={(e) => setDoc({ ...doc, content: e.target.value })} /></div>
              <button onClick={async () => {
                try {
                  await api.kb.addDocument(selected.key, doc)
                  setDoc({ title: '', content: '' })
                  setDocs(await api.kb.documents(selected.key))
                } catch (e: any) { setMsg(e.message) }
              }}>添加文档</button>

              <div className="muted" style={{ margin: '10px 0' }}>已有文档 {docs.length} 篇</div>

              <h2>检索测试</h2>
              <div className="row">
                <input style={{ flex: 1 }} value={query} onChange={(e) => setQuery(e.target.value)} />
                <button onClick={async () => {
                  const r = await api.kb.retrieve(selected.key, query)
                  setHits(r.hits || [])
                }}>检索</button>
              </div>
              {hits.map((h, i) => (
                <div key={i} className="list-item" style={{ marginTop: 8 }}>
                  <div className="row" style={{ justifyContent: 'space-between' }}>
                    <b>{h.title} · 第 {h.seq + 1} 块</b>
                    <span className="tag ai">相关度 {(h.score * 100).toFixed(0)}%</span>
                  </div>
                  <div className="muted" style={{ fontSize: 12.5 }}>{h.text.slice(0, 160)}…</div>
                </div>
              ))}
              {hits.length === 0 && <div className="muted" style={{ marginTop: 8 }}>没有命中片段</div>}
            </>
          )}
        </div>
      </div>
    </>
  )
}
