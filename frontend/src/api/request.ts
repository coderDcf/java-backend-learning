interface ApiEnvelope<T> {
  success: boolean
  message: string
  data: T
}

let csrfToken: string | null = null
let csrfHeaderName = 'X-XSRF-TOKEN'
let csrfRequest: Promise<string> | null = null

export async function ensureCsrfToken(): Promise<string> {
  if (csrfToken) return csrfToken
  if (csrfRequest) return csrfRequest

  csrfRequest = fetch('/api/auth/csrf', {
    credentials: 'same-origin',
    headers: { Accept: 'application/json' },
  })
    .then(async (response) => {
      const body = await response.json().catch(() => null) as ApiEnvelope<{
        token: string
        headerName: string
      }> | null
      if (!response.ok || !body?.success || !body.data.token) {
        throw new Error(body?.message ?? '无法建立安全会话')
      }
      csrfToken = body.data.token
      csrfHeaderName = body.data.headerName
      return csrfToken
    })
    .finally(() => {
      csrfRequest = null
    })
  return csrfRequest
}

export async function apiFetch(input: RequestInfo | URL, init: RequestInit = {}): Promise<Response> {
  const method = (init.method ?? 'GET').toUpperCase()
  const headers = new Headers(init.headers)
  if (!['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method)) {
    headers.set(csrfHeaderName, await ensureCsrfToken())
  }

  const response = await fetch(input, {
    ...init,
    credentials: 'same-origin',
    headers,
  })
  if (response.status === 401) {
    window.dispatchEvent(new CustomEvent('auth:unauthorized'))
  }
  return response
}

export function clearCsrfToken(): void {
  csrfToken = null
}
