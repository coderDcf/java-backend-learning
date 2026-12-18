export interface ConversationSummary {
  sessionId: string
  title: string
  lastMessage: string
  messageCount: number
  createdAt: string
  updatedAt: string
}

export interface StoredChatMessage {
  id: number
  sessionId: string
  taskId: string
  role: 'USER' | 'ASSISTANT'
  content: string
  createdAt: string
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

async function request<T>(url: string): Promise<T> {
  let response: Response

  try {
    response = await fetch(url)
  } catch {
    throw new Error('无法连接后端服务，请确认 Spring Boot 已启动')
  }

  const body = await response.json().catch(() => null) as ApiResponse<T> | null
  if (!response.ok || !body?.success) {
    throw new Error(body?.message ?? `请求失败（HTTP ${response.status}）`)
  }
  return body.data
}

export function getConversations(): Promise<ConversationSummary[]> {
  return request<ConversationSummary[]>('/api/assistant/sessions')
}

export function getConversationMessages(sessionId: string): Promise<StoredChatMessage[]> {
  return request<StoredChatMessage[]>(
    `/api/assistant/sessions/${encodeURIComponent(sessionId)}/messages`,
  )
}
