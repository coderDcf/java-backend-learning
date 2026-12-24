import { apiUrl } from './url'
import { apiFetch } from './request'

export interface AgentDetails {
  id: number
  slug: string
  name: string
  description: string | null
  systemPrompt: string
  modelName: string
  ragContextTokenBudget: number
  knowledgeBaseIds: number[]
  toolNames: string[]
  mcpServerKeys: string[]
  skillIds: number[]
  active: boolean
  createdAt: string
  updatedAt: string
}

export interface AgentInput {
  slug: string
  name: string
  description?: string | null
  systemPrompt: string
  modelName: string
  ragContextTokenBudget: number
  knowledgeBaseIds: number[]
  toolNames: string[]
  mcpServerKeys: string[]
  skillIds: number[]
  active: boolean
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await apiFetch(url, {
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

export function getAgents(): Promise<AgentDetails[]> {
  return request<AgentDetails[]>('/api/agents')
}

export function createAgent(input: AgentInput): Promise<AgentDetails> {
  return request<AgentDetails>('/api/agents', {
    method: 'POST',
    body: JSON.stringify(input),
  })
}

export function updateAgent(agentId: number, input: AgentInput): Promise<AgentDetails> {
  return request<AgentDetails>(apiUrl('/api/agents', { agentId }), {
    method: 'PUT',
    body: JSON.stringify(input),
  })
}

export function updateAgentStatus(agentId: number, active: boolean): Promise<AgentDetails> {
  return request<AgentDetails>(apiUrl('/api/agents/status', { agentId }), {
    method: 'PATCH',
    body: JSON.stringify({ active }),
  })
}

export async function deleteAgent(agentId: number): Promise<void> {
  await request<void>(apiUrl('/api/agents', { agentId }), { method: 'DELETE' })
}
