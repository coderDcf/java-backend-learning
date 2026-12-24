import { apiFetch, clearCsrfToken, ensureCsrfToken } from './request'

export type UserRole = 'ADMIN' | 'USER'

export interface CurrentUser {
  id: number
  username: string
  displayName: string
  role: UserRole
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

async function readResponse<T>(response: Response): Promise<T> {
  const body = await response.json().catch(() => null) as ApiResponse<T> | null
  if (!response.ok || !body?.success) {
    throw new Error(body?.message ?? `请求失败（HTTP ${response.status}）`)
  }
  return body.data
}

export async function getCurrentUser(): Promise<CurrentUser | null> {
  await ensureCsrfToken()
  const response = await apiFetch('/api/auth/me', { headers: { Accept: 'application/json' } })
  if (response.status === 401) return null
  return readResponse<CurrentUser>(response)
}

export async function login(username: string, password: string): Promise<CurrentUser> {
  const response = await apiFetch('/api/auth/login', {
    method: 'POST',
    headers: {
      Accept: 'application/json',
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({ username, password }),
  })
  return readResponse<CurrentUser>(response)
}

export async function logout(): Promise<void> {
  const response = await apiFetch('/api/auth/logout', {
    method: 'POST',
    headers: { Accept: 'application/json' },
  })
  await readResponse<null>(response)
  clearCsrfToken()
}
