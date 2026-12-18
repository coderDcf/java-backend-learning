export interface SystemPromptSettings {
  systemPrompt: string
  updatedAt: string | null
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  let response: Response

  try {
    response = await fetch(url, {
      ...init,
      headers: {
        'Content-Type': 'application/json',
        ...init?.headers,
      },
    })
  } catch {
    throw new Error('无法连接后端服务，请确认 Spring Boot 已启动')
  }

  const body = await response.json().catch(() => null) as ApiResponse<T> | null
  if (!response.ok || !body?.success) {
    throw new Error(body?.message ?? `请求失败（HTTP ${response.status}）`)
  }
  return body.data
}

export function getSystemPrompt(): Promise<SystemPromptSettings> {
  return request<SystemPromptSettings>('/api/assistant/system-prompt')
}

export function updateSystemPrompt(systemPrompt: string): Promise<SystemPromptSettings> {
  return request<SystemPromptSettings>('/api/assistant/system-prompt', {
    method: 'PUT',
    body: JSON.stringify({ systemPrompt }),
  })
}
