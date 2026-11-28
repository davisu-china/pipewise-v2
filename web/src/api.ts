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

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(BASE + path, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      'X-User': currentUser(),
      ...(init?.headers || {}),
    },
  })
  const body = (await res.json().catch(() => ({}))) as ApiResp<T>
  if (!res.ok || body.success === false) {
    const err = body.error
    const detail = err?.details ? ` ${JSON.stringify(err.details)}` : ''
    throw new Error((err?.message || res.statusText) + detail)
  }
  return body.data
}

export const api = {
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
  },
  agents: {
    list: () => request<any[]>('/agents'),
    get: (key: string) => request<any>(`/agents/${key}`),
    create: (body: any) => request<any>('/agents', { method: 'POST', body: JSON.stringify(body) }),
    saveDraft: (key: string, body: any) =>
      request<any>(`/agents/${key}/draft`, { method: 'PUT', body: JSON.stringify(body) }),
    test: (key: string, input: any) =>
      request<any>(`/agents/${key}/test`, { method: 'POST', body: JSON.stringify({ input }) }),
    publish: (key: string) => request<any>(`/agents/${key}/publish`, { method: 'POST' }),
  },
  ops: {
    incidents: () => request<any[]>('/ops/incidents'),
    stats: () => request<any>('/ops/stats'),
  },
}
