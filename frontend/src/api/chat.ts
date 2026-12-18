import type { ToolExecutionDetails } from './toolExecution'
import type { TokenUsageDetails } from './tokenUsage'

export interface ChatStreamEvent {
  type:
    | 'message.delta'
    | 'message.usage'
    | 'message.completed'
    | 'tool.started'
    | 'tool.completed'
    | 'tool.failed'
    | 'error'
  content: string
  sessionId: string
  taskId: string
  tool: ToolExecutionDetails | null
  usage: TokenUsageDetails | null
}

interface StreamOptions {
  signal: AbortSignal
  sessionId: string
  taskId: string
  onDelta: (content: string) => void
  onToolEvent?: (event: ChatStreamEvent) => void
  onUsage?: (usage: TokenUsageDetails) => void
}

export async function streamAssistantMessage(
  message: string,
  { signal, sessionId, taskId, onDelta, onToolEvent, onUsage }: StreamOptions,
): Promise<void> {
  let response: Response

  try {
    response = await fetch('/api/assistant/messages', {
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
    if (event.type === 'message.usage' && event.usage) onUsage?.(event.usage)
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
