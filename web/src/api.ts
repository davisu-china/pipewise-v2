export type ApiResp<T> = {
  success: boolean
  data: T
  error?: { code: string; message: string; details?: unknown }
}

const BASE = '/api/v2'

export function currentUser(): string {
  return localStorage.getItem('pw_user') || 'admin'
}

export function setUser(name: string) {
  localStorage.setItem('pw_user', name)
}

export function token(): string {
  return localStorage.getItem('pw_token') || ''
}

export function setToken(value: string) {
  localStorage.setItem('pw_token', value)
}

export function clearToken() {
  localStorage.removeItem('pw_token')
  localStorage.removeItem('pw_display')
}

export function displayName(): string {
  return localStorage.getItem('pw_display') || ''
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(BASE + path, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      'X-User': currentUser(),
      ...(token() ? { Authorization: `Bearer ${token()}` } : {}),
      ...(init?.headers || {}),
    },
  })
  if (res.status === 401 && !path.startsWith('/auth/')) {
    clearToken()
    window.location.hash = '#/login'
  }
  const body = (await res.json().catch(() => ({}))) as ApiResp<T>
  if (!res.ok || body.success === false) {
    const err = body.error
    const detail = err?.details ? ` ${JSON.stringify(err.details)}` : ''
    throw new Error((err?.message || res.statusText) + detail)
  }
  return body.data
}

export const api = {
  auth: {
    login: (username: string, password: string) =>
      request<{ token: string; username: string; displayName: string; roles: string }>('/auth/login', {
        method: 'POST',
        body: JSON.stringify({ username, password }),
      }),
  },
  kb: {
    list: () => request<any[]>('/kb'),
    create: (body: any) => request<any>('/kb', { method: 'POST', body: JSON.stringify(body) }),
    documents: (key: string) => request<any[]>(`/kb/${key}/documents`),
    addDocument: (key: string, body: any) =>
      request<any>(`/kb/${key}/documents`, { method: 'POST', body: JSON.stringify(body) }),
    retrieve: (key: string, query: string, topK = 5) =>
      request<any>(`/kb/${key}/retrieve`, { method: 'POST', body: JSON.stringify({ query, topK }) }),
  },
  me: () => request<{ id: string; name: string }>('/me'),
  definitions: {
    list: () => request<any[]>('/definitions'),
    get: (key: string) => request<any>(`/definitions/${key}`),
    saveDraft: (key: string, body: any) =>
      request<any>(`/definitions/${key}/draft`, { method: 'PUT', body: JSON.stringify(body) }),
    validate: (key: string) => request<any>(`/definitions/${key}/validate`, { method: 'POST' }),
    publish: (key: string) => request<any>(`/definitions/${key}/publish`, { method: 'POST' }),
    versions: (key: string) => request<any[]>(`/definitions/${key}/versions`),
  },
  instances: {
    list: (params: Record<string, string> = {}) => {
      const q = new URLSearchParams(params).toString()
      return request<any[]>(`/instances${q ? `?${q}` : ''}`)
    },
    start: (body: any) => request<any>('/instances', { method: 'POST', body: JSON.stringify(body) }),
    get: (id: string) => request<any>(`/instances/${id}`),
    terminate: (id: string, reason: string) =>
      request<void>(`/instances/${id}/terminate`, { method: 'POST', body: JSON.stringify({ reason }) }),
    withdraw: (id: string) => request<void>(`/instances/${id}/withdraw`, { method: 'POST' }),
  },
  tasks: {
    list: (params: Record<string, string> = {}) => {
      const q = new URLSearchParams(params).toString()
      return request<any[]>(`/tasks${q ? `?${q}` : ''}`)
    },
    get: (id: number | string) => request<any>(`/tasks/${id}`),
    complete: (id: number | string, body: any) =>
      request<any>(`/tasks/${id}/complete`, { method: 'POST', body: JSON.stringify(body) }),
    review: (id: number | string, body: any) =>
      request<any>(`/tasks/${id}/review`, { method: 'POST', body: JSON.stringify(body) }),
    transfer: (id: number | string, to: string, comment: string) =>
      request<any>(`/tasks/${id}/transfer`, { method: 'POST', body: JSON.stringify({ to, comment }) }),
    addSign: (id: number | string, assignee: string) =>
      request<any>(`/tasks/${id}/add-sign`, { method: 'POST', body: JSON.stringify({ assignee }) }),
    returnToStart: (id: number | string, reason: string) =>
      request<void>(`/tasks/${id}/return`, { method: 'POST', body: JSON.stringify({ reason }) }),
  },
  agents: {
    list: () => request<any[]>('/agents'),
    get: (key: string) => request<any>(`/agents/${key}`),
    create: (body: any) => request<any>('/agents', { method: 'POST', body: JSON.stringify(body) }),
    saveDraft: (key: string, body: any) =>
      request<any>(`/agents/${key}/draft`, { method: 'PUT', body: JSON.stringify(body) }),
    test: (key: string, input: any) =>
      request<any>(`/agents/${key}/test`, { method: 'POST', body: JSON.stringify({ input }) }),
    publish: (key: string, body: any = {}) =>
      request<any>(`/agents/${key}/publish`, { method: 'POST', body: JSON.stringify(body) }),
  },
  copilot: {
    generate: (description: string) =>
      request<any>('/copilot/flows:generate', { method: 'POST', body: JSON.stringify({ description }) }),
  },
  evals: {
    datasets: (key: string) => request<any[]>(`/agents/${key}/datasets`),
    createDataset: (key: string, name: string) =>
      request<any>(`/agents/${key}/datasets`, { method: 'POST', body: JSON.stringify({ name }) }),
    cases: (datasetId: number) => request<any[]>(`/datasets/${datasetId}/cases`),
    addCase: (datasetId: number, body: any) =>
      request<any>(`/datasets/${datasetId}/cases`, { method: 'POST', body: JSON.stringify(body) }),
    run: (key: string, datasetId: number) =>
      request<any>(`/agents/${key}/eval-runs`, { method: 'POST', body: JSON.stringify({ datasetId }) }),
    runs: (key: string) => request<any[]>(`/agents/${key}/eval-runs`),
    runDetail: (id: number) => request<any>(`/eval-runs/${id}`),
  },
  webhooks: {
    list: () => request<any[]>('/webhooks'),
    create: (body: any) => request<any>('/webhooks', { method: 'POST', body: JSON.stringify(body) }),
    remove: (id: number) => request<void>(`/webhooks/${id}`, { method: 'DELETE' }),
    deliveries: () => request<any[]>('/webhooks/deliveries'),
    events: () => request<any>('/webhooks/events'),
  },
  ops: {
    incidents: () => request<any[]>('/ops/incidents'),
    stats: () => request<any>('/ops/stats'),
  },
}
