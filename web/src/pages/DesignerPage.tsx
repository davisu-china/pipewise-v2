import { useCallback, useEffect, useMemo, useState } from 'react'
import { useParams, Link } from 'react-router-dom'
import {
  ReactFlow, Background, Controls, applyNodeChanges, applyEdgeChanges, addEdge,
  type Node, type Edge, type NodeChange, type EdgeChange, type Connection, type NodeMouseHandler, type EdgeMouseHandler,
} from '@xyflow/react'
import { api } from '../api'
import FormDesigner, { type FormSchema } from '../components/FormDesigner'

const NODE_TYPES = [
  { type: 'start', label: '开始' },
  { type: 'approval', label: '审批' },
  { type: 'form', label: '人工填写' },
  { type: 'ai_agent', label: 'AI 节点' },
  { type: 'exclusive_gateway', label: '排他网关' },
  { type: 'parallel_gateway', label: '并行网关' },
  { type: 'assign', label: '赋值' },
  { type: 'wait', label: '等待' },
  { type: 'service', label: '服务调用' },
  { type: 'end', label: '结束' },
]

const OUTCOMES = ['ok', 'approve', 'reject', 'need_human', 'failed']

function schemaToRf(schema: any): { nodes: Node[]; edges: Edge[] } {
  const nodes: Node[] = (schema?.nodes || []).map((n: any, i: number) => ({
    id: n.id,
    position: n.position || { x: 80 + (i % 4) * 220, y: 60 + Math.floor(i / 4) * 140 },
    data: { label: `${n.name || n.id}`, type: n.type, name: n.name || '', config: n.config || {} },
  }))
  const edges: Edge[] = (schema?.edges || []).map((e: any) => ({
    id: e.id,
    source: e.from,
    target: e.to,
    label: e.isDefault ? '默认' : (e.condition ? `条件: ${e.condition}` : (e.on || 'ok')),
    data: { on: e.on || 'ok', condition: e.condition || '', isDefault: !!e.isDefault, order: e.order || 1 },
  }))
  return { nodes, edges }
}

export default function DesignerPage() {
  const { key = '' } = useParams()
  const [def, setDef] = useState<any>(null)
  const [nodes, setNodes] = useState<Node[]>([])
  const [edges, setEdges] = useState<Edge[]>([])
  const [sel, setSel] = useState<{ kind: 'node' | 'edge'; id: string } | null>(null)
  const [configText, setConfigText] = useState('{}')
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null)
  const [versions, setVersions] = useState<any[]>([])
  const [variables, setVariables] = useState('[]')
  const [formOpen, setFormOpen] = useState(false)

  const load = useCallback(async () => {
    try {
      const data = await api.definitions.get(key)
      setDef(data.definition)
      const rf = schemaToRf(data.definition.draftSchema)
      setNodes(rf.nodes)
      setEdges(rf.edges)
      setVariables(JSON.stringify(data.definition.draftSchema?.variables || [], null, 2))
      setVersions(data.versions || [])
    } catch (e: any) { setMsg({ ok: false, text: e.message }) }
  }, [key])

  useEffect(() => { load() }, [load])

  const buildSchema = useCallback(() => {
    let vars: any[] = []
    try { vars = JSON.parse(variables) } catch { vars = [] }
    return {
      schemaVersion: '2',
      key,
      name: def?.name || key,
      settings: def?.draftSchema?.settings || { maxSteps: 500, maxNodeActivations: 20 },
      variables: vars,
      nodes: nodes.map((n) => ({
        id: n.id,
        type: (n.data as any).type,
        name: (n.data as any).name,
        position: n.position,
        config: (n.data as any).config || {},
      })),
      edges: edges.map((e) => ({
        id: e.id,
        from: e.source,
        to: e.target,
        on: (e.data as any)?.on || 'ok',
        condition: (e.data as any)?.condition || undefined,
        isDefault: !!(e.data as any)?.isDefault,
        order: (e.data as any)?.order || 1,
      })),
    }
  }, [nodes, edges, variables, def, key])

  const save = async () => {
    try {
      const saved = await api.definitions.saveDraft(key, {
        name: def?.name || key, description: def?.description || '', schema: buildSchema(), draftRev: def?.draftRev || 0,
      })
      setDef(saved)
      setMsg({ ok: true, text: `草稿已保存（修订 ${saved.draftRev}）` })
    } catch (e: any) { setMsg({ ok: false, text: e.message }) }
  }

  const validate = async () => {
    await save()
    try {
      const r = await api.definitions.validate(key)
      setMsg(r.valid ? { ok: true, text: '校验通过，可以发布' } : { ok: false, text: r.errors.join('；') })
    } catch (e: any) { setMsg({ ok: false, text: e.message }) }
  }

  const publish = async () => {
    await save()
    try {
      const v = await api.definitions.publish(key)
      setMsg({ ok: true, text: `已发布 v${v.version}` })
      await load()
    } catch (e: any) { setMsg({ ok: false, text: e.message }) }
  }

  const generate = async () => {
    const description = prompt('用一句话描述流程，例如：员工请假，三天以内主管批，超过三天加部门负责人')
    if (!description) return
    try {
      const r = await api.copilot.generate(description)
      const rf = schemaToRf(r.schema)
      setNodes(rf.nodes)
      setEdges(rf.edges)
      setVariables(JSON.stringify(r.schema.variables || [], null, 2))
      setMsg({ ok: r.valid, text: r.valid
        ? `已生成草稿（${r.source === 'template' ? '模板' : '模型'}），检查后保存`
        : `已生成草稿，但仍有问题：${r.errors.join('；')}` })
    } catch (e: any) { setMsg({ ok: false, text: e.message }) }
  }

  const addNode = (type: string) => {
    const id = `${type}_${Date.now().toString(36).slice(-4)}`
    const config = type === 'ai_agent' ? { agentKey: 'risk', confidenceThreshold: 0.7, inputMapping: { amount: 'ctx.amount' }, outputMapping: { risk: 'output.riskLevel' } } : {}
    setNodes((ns) => [...ns, {
      id,
      position: { x: 140 + (ns.length % 4) * 210, y: 80 + Math.floor(ns.length / 4) * 130 },
      data: { label: id, type, name: id, config },
    }])
  }

  const onNodesChange = useCallback((c: NodeChange[]) => setNodes((ns) => applyNodeChanges(c, ns)), [])
  const onEdgesChange = useCallback((c: EdgeChange[]) => setEdges((es) => applyEdgeChanges(c, es)), [])
  const onConnect = useCallback((c: Connection) => {
    setEdges((es) => addEdge({ ...c, id: `e_${Date.now().toString(36)}`, label: 'ok', data: { on: 'ok', order: 1 } }, es))
  }, [])

  const onNodeClick: NodeMouseHandler = (_, n) => {
    setSel({ kind: 'node', id: n.id })
    setConfigText(JSON.stringify((n.data as any).config || {}, null, 2))
  }
  const onEdgeClick: EdgeMouseHandler = (_, e) => setSel({ kind: 'edge', id: e.id })

  const selected = useMemo(() => {
    if (!sel) return null
    return sel.kind === 'node' ? nodes.find((n) => n.id === sel.id) : edges.find((e) => e.id === sel.id)
  }, [sel, nodes, edges])

  const applyNodeConfig = () => {
    if (!sel || sel.kind !== 'node') return
    let config: any
    try { config = JSON.parse(configText || '{}') } catch { setMsg({ ok: false, text: '节点配置不是合法 JSON' }); return }
    setNodes((ns) => ns.map((n) => (n.id === sel.id ? { ...n, data: { ...n.data, config } } : n)))
    setMsg({ ok: true, text: '节点配置已应用（记得保存）' })
  }

  const updateEdge = (patch: any) => {
    if (!sel || sel.kind !== 'edge') return
    setEdges((es) => es.map((e) => {
      if (e.id !== sel.id) return e
      const data = { ...(e.data as any), ...patch }
      const label = data.isDefault ? '默认' : (data.condition ? `条件: ${data.condition}` : data.on)
      return { ...e, data, label }
    }))
  }

  return (
    <>
      <div className="row" style={{ justifyContent: 'space-between' }}>
        <div>
          <h1>{def?.name || key}</h1>
          <div className="sub">{key} · 草稿修订 {def?.draftRev ?? 0} {def?.defaultVersion ? `· 默认版本 v${def.defaultVersion}` : '· 未发布'}</div>
        </div>
        <div className="row">
          <Link to="/definitions">← 返回</Link>
          <button onClick={save}>保存草稿</button>
          <button onClick={validate}>校验</button>
          <button className="primary" onClick={publish}>发布新版本</button>
        </div>
      </div>

      {msg && <div className={msg.ok ? 'okbox' : 'error'} style={{ marginBottom: 12 }}>{msg.text}</div>}

      <div className="palette">
        {NODE_TYPES.map((t) => <button key={t.type} className="small" onClick={() => addNode(t.type)}>+ {t.label}</button>)}
        <button className="small primary" onClick={generate}>✨ AI 生成流程</button>
      </div>

      <div className="designer">
        <div className="canvas">
          <ReactFlow
            nodes={nodes} edges={edges}
            onNodesChange={onNodesChange} onEdgesChange={onEdgesChange}
            onConnect={onConnect} onNodeClick={onNodeClick} onEdgeClick={onEdgeClick}
            fitView
          >
            <Background />
            <Controls />
          </ReactFlow>
        </div>
        <div className="panel panel-scroll">
          <h2 style={{ marginTop: 0 }}>配置</h2>
          {!selected && <div className="muted">选择左侧节点或连线。</div>}
          {selected && sel?.kind === 'node' && (
            <>
              <div className="field">
                <label>节点名称</label>
                <input value={(selected.data as any).name || ''} onChange={(e) => {
                  const name = e.target.value
                  setNodes((ns) => ns.map((n) => n.id === sel.id ? { ...n, data: { ...n.data, name, label: name } } : n))
                }} />
              </div>
              <div className="field">
                <label>类型</label>
                <input value={(selected.data as any).type} disabled />
              </div>
              <div className="field">
                <label>配置（JSON）</label>
                <textarea style={{ minHeight: 200 }} value={configText} onChange={(e) => setConfigText(e.target.value)} />
              </div>
              <button className="primary small" onClick={applyNodeConfig}>应用配置</button>
              {(selected.data as any).type === 'approval' || (selected.data as any).type === 'form' ? (
                <button className="small" style={{ marginLeft: 6 }} onClick={() => setFormOpen(true)}>可视化编辑表单</button>
              ) : null}
            </>
          )}
          {selected && sel?.kind === 'edge' && (
            <>
              <div className="field">
                <label>结局 on</label>
                <select value={(selected.data as any).on} onChange={(e) => updateEdge({ on: e.target.value })}>
                  {OUTCOMES.map((o) => <option key={o}>{o}</option>)}
                </select>
              </div>
              <div className="field">
                <label>条件（仅排他网关使用）</label>
                <input value={(selected.data as any).condition || ''} onChange={(e) => updateEdge({ condition: e.target.value })} />
              </div>
              <div className="field">
                <label><input type="checkbox" style={{ width: 'auto' }} checked={(selected.data as any).isDefault}
                  onChange={(e) => updateEdge({ isDefault: e.target.checked })} /> 默认边</label>
              </div>
              <button className="danger small" onClick={() => { setEdges((es) => es.filter((e) => e.id !== sel.id)); setSel(null) }}>删除连线</button>
            </>
          )}
          <h2>变量声明（JSON）</h2>
          <textarea value={variables} onChange={(e) => setVariables(e.target.value)} />
          <h2>版本</h2>
          {versions.map((v) => (
            <div key={v.id} className="row" style={{ justifyContent: 'space-between' }}>
              <span>v{v.version}</span>
              <span className="muted">{v.contentHash.slice(0, 8)}</span>
            </div>
          ))}
          {versions.length === 0 && <div className="muted">还没有发布版本</div>}
        </div>
      </div>

      {formOpen && selected && sel?.kind === 'node' && (
        <FormDesigner
          value={((selected.data as any).config?.form || { fields: [] }) as FormSchema}
          onChange={(form) => {
            setNodes((ns) => ns.map((n) => n.id === sel.id
              ? { ...n, data: { ...n.data, config: { ...((n.data as any).config || {}), form } } }
              : n))
            setConfigText(JSON.stringify({ ...((selected.data as any).config || {}), form }, null, 2))
            setMsg({ ok: true, text: '表单定义已更新（记得保存草稿）' })
          }}
          onClose={() => setFormOpen(false)}
        />
      )}
    </>
  )
}
