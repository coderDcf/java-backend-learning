import { apiUrl } from './url'
import { apiFetch } from './request'

export interface ToolDefinitionDetails {
  name: string
  description: string
  sourceType: 'LOCAL' | 'MCP' | string
  inputSchema: string
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

export async function getTools(agentId: number): Promise<ToolDefinitionDetails[]> {
  return requestTools(apiUrl('/api/agents/tools', { agentId }))
}

export async function getAvailableTools(): Promise<ToolDefinitionDetails[]> {
  return requestTools('/api/tools')
}

async function requestTools(url: string): Promise<ToolDefinitionDetails[]> {
  let response: Response

  try {
    response = await apiFetch(url)
  } catch {
    throw new Error('无法连接后端服务，请确认 Spring Boot 已启动')
  }

  const body = await response.json().catch(() => null) as ApiResponse<ToolDefinitionDetails[]> | null
  if (!response.ok || !body?.success) {
    throw new Error(body?.message ?? `请求失败（HTTP ${response.status}）`)
  }
  return body.data
}
