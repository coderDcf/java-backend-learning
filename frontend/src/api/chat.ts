import type { ToolExecutionDetails } from './toolExecution'
import type { TokenUsageDetails } from './tokenUsage'
import type { KnowledgeSearchResult } from './knowledge'
import type { KnowledgeTraceDetails, ReasoningTraceDetails } from './reasoning'
import { apiUrl } from './url'
import { apiFetch } from './request'

export interface ChatStreamEvent {
  type:
    | 'message.delta'
    | 'message.reasoning.delta'
    | 'message.usage'
    | 'message.reasoning'
    | 'message.completed'
    | 'knowledge.started'
    | 'knowledge.completed'
    | 'knowledge.failed'
    | 'tool.started'
    | 'tool.completed'
    | 'tool.failed'
    | 'citation'
    | 'error'
  content: string
  sessionId: string
  taskId: string
  tool: ToolExecutionDetails | null
  usage: TokenUsageDetails | null
  citation: KnowledgeSearchResult | null
  knowledge: KnowledgeTraceDetails | null
  reasoning: ReasoningTraceDetails | null
}

interface StreamOptions {
  agentId: number
  signal: AbortSignal
  sessionId: string
  taskId: string
  onDelta: (content: string) => void
  onReasoningDelta?: (content: string) => void
  onToolEvent?: (event: ChatStreamEvent) => void
  onUsage?: (usage: TokenUsageDetails) => void
  onCitation?: (citation: KnowledgeSearchResult) => void
  onKnowledgeEvent?: (event: ChatStreamEvent) => void
  onReasoning?: (reasoning: ReasoningTraceDetails) => void
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

export async function cancelAssistantMessage(
  agentId: number,
  sessionId: string,
  taskId: string,
): Promise<boolean> {
  let response: Response
  try {
    response = await apiFetch(apiUrl('/api/agents/messages/cancel', { agentId, sessionId, taskId }), {
      method: 'POST',
      headers: { Accept: 'application/json' },
    })
  } catch {
    throw new Error('无法确认模型终止状态，请检查后端服务')
  }

  const body = await response.json().catch(() => null) as ApiResponse<boolean> | null
  if (!response.ok || !body?.success) {
    throw new Error(body?.message ?? `终止请求失败（HTTP ${response.status}）`)
  }
  return body.data
}

export async function streamAssistantMessage(
  message: string,
  {
    signal,
    agentId,
    sessionId,
    taskId,
    onDelta,
    onReasoningDelta,
    onToolEvent,
    onUsage,
    onCitation,
    onKnowledgeEvent,
    onReasoning,
  }: StreamOptions,
): Promise<void> {
  let response: Response

  try {
    response = await apiFetch(apiUrl('/api/agents/messages', { agentId }), {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream, application/json',
      },
      body: JSON.stringify({ sessionId, taskId, message }),
      signal,
    })
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error
    throw new Error('无法连接后端服务，请确认 Spring Boot 已在 8080 端口启动')
  }

  if (!response.ok) {
    const body = await response.json().catch(() => null) as { message?: string } | null
    throw new Error(body?.message ?? `请求失败（HTTP ${response.status}）`)
  }

  if (!response.body) {
    throw new Error('当前浏览器无法读取流式响应')
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''

  const consumeBlock = (block: string) => {
    const data = block
      .split('\n')
      .filter((line) => line.startsWith('data:'))
      .map((line) => line.slice(5).trimStart())
      .join('\n')

    if (!data) return

    const event = JSON.parse(data) as ChatStreamEvent
    if (event.type === 'message.delta') onDelta(event.content)
    if (event.type === 'message.reasoning.delta') onReasoningDelta?.(event.content)
    if (event.type === 'message.usage' && event.usage) onUsage?.(event.usage)
    if (event.type === 'message.reasoning' && event.reasoning) onReasoning?.(event.reasoning)
    if (event.type === 'citation' && event.citation) onCitation?.(event.citation)
    if (event.type.startsWith('knowledge.')) onKnowledgeEvent?.(event)
    if (event.type.startsWith('tool.')) onToolEvent?.(event)
    if (event.type === 'error') throw new Error(event.content)
  }

  while (true) {
    const { value, done } = await reader.read()
    buffer += decoder.decode(value, { stream: !done }).replaceAll('\r\n', '\n')

    let separator = buffer.indexOf('\n\n')
    while (separator >= 0) {
      consumeBlock(buffer.slice(0, separator))
      buffer = buffer.slice(separator + 2)
      separator = buffer.indexOf('\n\n')
    }

    if (done) break
  }

  if (buffer.trim()) consumeBlock(buffer)
}
