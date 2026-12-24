import type { ToolExecutionDetails } from './toolExecution'
import type { TokenUsageDetails } from './tokenUsage'
import type { KnowledgeSearchResult } from './knowledge'
import type { ReasoningTraceDetails } from './reasoning'
import { apiUrl } from './url'
import { apiFetch } from './request'

export interface ConversationSummary {
  sessionId: string
  title: string
  messageCount: number
  createdAt: string
  updatedAt: string
}

export interface ConversationPage {
  items: ConversationSummary[]
  page: number
  pageSize: number
  hasMore: boolean
}

export interface StoredChatMessage {
  id: number
  sessionId: string
  taskId: string
  role: 'USER' | 'ASSISTANT'
  content: string
  createdAt: string
  usage: TokenUsageDetails | null
  tools: ToolExecutionDetails[]
  citations: KnowledgeSearchResult[]
  reasoning: ReasoningTraceDetails | null
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  let response: Response

  try {
    response = await apiFetch(url, init)
  } catch {
    throw new Error('无法连接后端服务，请确认 Spring Boot 已启动')
  }

  const body = await response.json().catch(() => null) as ApiResponse<T> | null
  if (!response.ok || !body?.success) {
    throw new Error(body?.message ?? `请求失败（HTTP ${response.status}）`)
  }
  return body.data
}

export function getConversations(
  agentId: number,
  page = 1,
  pageSize = 20,
): Promise<ConversationPage> {
  return request<ConversationPage>(apiUrl('/api/agents/sessions', { agentId, page, pageSize }))
}

export function getConversationMessages(agentId: number, sessionId: string): Promise<StoredChatMessage[]> {
  return request<StoredChatMessage[]>(apiUrl('/api/agents/sessions/messages', { agentId, sessionId }))
}

export async function deleteConversation(agentId: number, sessionId: string): Promise<void> {
  await request<void>(apiUrl('/api/agents/sessions', { agentId, sessionId }), {
    method: 'DELETE',
  })
}
