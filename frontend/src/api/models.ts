import { apiUrl } from './url'
import { apiFetch } from './request'

export interface ModelOption {
  id: string
  provider: 'Qwen' | 'DeepSeek' | 'GLM'
  profile: string
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

export async function getAvailableModels(refresh = false): Promise<ModelOption[]> {
  let response: Response
  try {
    response = await apiFetch(apiUrl('/api/assistant/models', { refresh }))
  } catch {
    throw new Error('无法连接后端服务，请确认 Spring Boot 已启动')
  }

  const body = await response.json().catch(() => null) as ApiResponse<ModelOption[]> | null
  if (!response.ok || !body?.success) {
    throw new Error(body?.message ?? `请求失败（HTTP ${response.status}）`)
  }
  return body.data
}
