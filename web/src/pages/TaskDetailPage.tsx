import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api'
import FormRenderer from '../components/FormRenderer'

export default function TaskDetailPage() {
  const { id = '' } = useParams()
  const [data, setData] = useState<any>(null)
  const [formData, setFormData] = useState<Record<string, any>>({})
  const [comment, setComment] = useState('')
  const [reviewJson, setReviewJson] = useState('{}')
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null)

  const load = async () => {
    try {
      const d = await api.tasks.get(id)
      setData(d)
      setFormData(d.variables || {})
      if (d.task?.aiOutput) setReviewJson(JSON.stringify(d.task.aiOutput, null, 2))
    } catch (e: any) { setMsg({ ok: false, text: e.message }) }
  }
  useEffect(() => { load() }, [id])

  if (!data) return <div className="muted">加载中…</div>
  const { task, instance, node, form } = data
  const done = task.status !== 'CREATED'
  const isReview = task.taskKind === 'AI_REVIEW'

  const act = async (fn: () => Promise<any>, okText: string) => {
    try {
      await fn()
      setMsg({ ok: true, text: okText })
      await load()
    } catch (e: any) { setMsg({ ok: false, text: e.message }) }
  }

  return (
    <>
      <div className="row" style={{ justifyContent: 'space-between' }}>
        <div>
          <h1>{task.title}</h1>
          <div className="sub">
            <Link to={`/instances/${instance.id}`}>{instance.title}</Link> · {task.nodeId} ·
            <span className={`tag ${isReview ? 'ai' : 'muted'}`} style={{ marginLeft: 6 }}>{task.taskKind}</span>
            <span className="tag muted" style={{ marginLeft: 6 }}>{task.status}</span>
          </div>
        </div>
        <Link to="/tasks">← 返回待办</Link>
      </div>

      {msg && <div className={msg.ok ? 'okbox' : 'error'} style={{ marginBottom: 12 }}>{msg.text}</div>}

      <div className="grid2">
        <div>
          {isReview ? (
            <div className="panel" style={{ marginBottom: 16 }}>
              <h2 style={{ marginTop: 0 }}>AI 输出与依据</h2>
              {task.aiOutput?.confidence !== undefined && (
                <div className="row" style={{ marginBottom: 8 }}>
                  <span className="tag ai">置信度 {Number(task.aiOutput.confidence).toFixed(2)}</span>
                  <span className="muted">低于阈值或命中规则时会转到这里，由人决定。</span>
                </div>
              )}
              <pre>{JSON.stringify(task.aiOutput, null, 2)}</pre>
              {!done && (
                <>
                  <div className="field" style={{ marginTop: 12 }}>
                    <label>修改后的输出（JSON，可编辑）</label>
                    <textarea style={{ minHeight: 180 }} value={reviewJson} onChange={(e) => setReviewJson(e.target.value)} />
                  </div>
                  <div className="field">
                    <label>意见</label>
                    <input value={comment} onChange={(e) => setComment(e.target.value)} />
                  </div>
                  <div className="row">
                    <button className="primary" onClick={() => act(() => api.tasks.review(task.id, { action: 'accept', comment }), '已采纳')}>采纳</button>
                    <button onClick={() => {
                      let output
                      try { output = JSON.parse(reviewJson) } catch { setMsg({ ok: false, text: '输出不是合法 JSON' }); return }
                      act(() => api.tasks.review(task.id, { action: 'edit', output, comment }), '已修改并采纳')
                    }}>修改后采纳</button>
                    <button className="danger" onClick={() => {
                      let output
                      try { output = JSON.parse(reviewJson) } catch { setMsg({ ok: false, text: '输出不是合法 JSON' }); return }
                      act(() => api.tasks.review(task.id, { action: 'override', output, comment }), '已推翻并手工填写')
                    }}>推翻并手工填写</button>
                  </div>
                </>
              )}
            </div>
          ) : (
            <div className="panel" style={{ marginBottom: 16 }}>
              <h2 style={{ marginTop: 0 }}>{task.taskKind === 'FORM' ? '填写' : '审批'}</h2>
              {form?.fields?.length ? (
                <FormRenderer fields={form.fields} value={formData} onChange={setFormData} disabled={done} />
              ) : (
                <div className="muted">该节点没有绑定表单。</div>
              )}
              <div className="field" style={{ marginTop: 12 }}>
                <label>意见</label>
                <input value={comment} onChange={(e) => setComment(e.target.value)} disabled={done} />
              </div>
              {!done && (
                <div className="row">
                  {task.taskKind === 'FORM' ? (
                    <button className="primary" onClick={() => act(
                      () => api.tasks.complete(task.id, { version: task.version, verdict: 'submit', comment, formData }),
                      '已提交')}>提交</button>
                  ) : (
                    <>
                      <button className="primary" onClick={() => act(
                        () => api.tasks.complete(task.id, { version: task.version, verdict: 'approve', comment, formData }),
                        '已同意')}>同意</button>
                      <button className="danger" onClick={() => act(
                        () => api.tasks.complete(task.id, { version: task.version, verdict: 'reject', comment, formData }),
                        '已否决')}>否决</button>
                    </>
                  )}
                  <button className="ghost small" onClick={() => {
                    const to = prompt('转交给谁（用户或角色，如 role:legal）')
                    if (to) act(() => api.tasks.transfer(task.id, to, comment), '已转交')
                  }}>转交</button>
                  <button className="ghost small" onClick={() => {
                    const who = prompt('加签给谁')
                    if (who) act(() => api.tasks.addSign(task.id, who), '已加签')
                  }}>加签</button>
                  <button className="ghost small" onClick={() => {
                    if (confirm('退回发起人？实例轮次会 +1，当前在途任务会被取消。')) {
                      act(() => api.tasks.returnToStart(task.id, '审批退回'), '已退回发起人')
                    }
                  }}>退回发起人</button>
                </div>
              )}
            </div>
          )}

          {task.aiOutput && !isReview && (
            <div className="panel">
              <h2 style={{ marginTop: 0 }}>AI 结论</h2>
              <pre>{JSON.stringify(task.aiOutput, null, 2)}</pre>
            </div>
          )}
        </div>

        <div className="panel">
          <h2 style={{ marginTop: 0 }}>上下文</h2>
          <div className="muted" style={{ marginBottom: 8 }}>当前变量（只读）</div>
          <pre>{JSON.stringify(data.variables, null, 2)}</pre>
          {data.variables?.risk && (
            <div className="okbox" style={{ marginTop: 10 }}>
              风险评估：{String(data.variables.risk.level ?? data.variables.risk)} · 由 AI 节点产出
            </div>
          )}
        </div>
      </div>
    </>
  )
}
