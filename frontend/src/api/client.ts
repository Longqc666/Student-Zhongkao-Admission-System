export const apiBase = '/api/v1'

export interface ApiErrorBody {
  code?: string
  message?: string
}

export class ApiError extends Error {
  readonly status: number
  readonly code: string

  constructor(message: string, status = 0, code = '') {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

/**
 * 统一的后端请求入口：拼 baseURL、解析 JSON、把 HTTP 错误归一化成 ApiError。
 * 各页面不要再直接 fetch，避免每个接口各写一遍错误处理。
 */
export async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const url = path.startsWith('http') ? path : `${apiBase}${path}`
  let response: Response
  try {
    response = await fetch(url, init)
  } catch {
    throw new ApiError('无法连接后端，请确认服务已启动。', 0, 'NETWORK_ERROR')
  }

  const payload = (await response.json().catch(() => null)) as unknown

  if (!response.ok) {
    const body = (payload ?? {}) as ApiErrorBody
    throw new ApiError(
      body.message || `请求失败（HTTP ${response.status}）。`,
      response.status,
      body.code || '',
    )
  }
  if (payload === null) {
    throw new ApiError('后端返回的不是合法 JSON。', response.status, 'INVALID_JSON')
  }
  return payload as T
}

export const api = {
  health: () => request<Health>('/health'),
  datasets: () => request<Dataset[]>('/datasets'),
}

import type { Dataset, Health } from '../types/api'
