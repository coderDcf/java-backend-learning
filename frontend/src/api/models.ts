export interface ModelOption {
  id: string
  provider: 'Qwen' | 'DeepSeek' | 'GLM'
  profile: string
}

export interface ModelCatalog {
  currentModel: string
  models: ModelOption[]
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

interface AssistantStatus {
  provider: string
  model: string
  configured: boolean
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

export function getAvailableModels(refresh = false): Promise<ModelCatalog> {
  return request<ModelCatalog>(`/api/assistant/models?refresh=${refresh}`)
}

export function selectModel(model: string): Promise<AssistantStatus> {
  return request<AssistantStatus>('/api/assistant/model', {
    method: 'PUT',
    body: JSON.stringify({ model }),
  })
}
