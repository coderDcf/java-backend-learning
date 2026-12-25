import { Alert, Button, Tooltip, Typography } from 'antd'
import { CheckOutlined, CopyOutlined, LoadingOutlined, RobotOutlined } from '@ant-design/icons'
import ReactMarkdown from 'react-markdown'
import remarkGfm from 'remark-gfm'
import type { KnowledgeSearchResult } from '../../api/knowledge'
import type { ReasoningTraceDetails, ThinkingStepDetails } from '../../api/reasoning'
import type { TokenUsageDetails } from '../../api/tokenUsage'
import type { ToolExecutionDetails } from '../../api/toolExecution'
import { ReasoningPanel, ThinkingProcessPanel } from './ChatMessagePanels'

const { Text } = Typography

export interface ChatMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  taskId: string
  createdAt: string
  usage?: TokenUsageDetails | null
  tools?: ToolExecutionDetails[]
  citations?: KnowledgeSearchResult[]
  reasoning?: ReasoningTraceDetails | null
  reasoningContent?: string | null
  thinkingSteps?: ThinkingStepDetails[]
  cancelled?: boolean
}

function formatMessageTime(value: string): string {
  const date = new Date(value)
  const now = new Date()
  const isToday = date.getFullYear() === now.getFullYear()
    && date.getMonth() === now.getMonth()
    && date.getDate() === now.getDate()

  return new Intl.DateTimeFormat('zh-CN', {
    ...(isToday ? {} : { month: '2-digit', day: '2-digit' }),
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(date)
}

export function ChatConversation({
  messages,
  responding,
  generationStatus,
  copiedMessageId,
  error,
  onCopyQuestion,
  onPanelToggle,
  onDismissError,
}: {
  messages: ChatMessage[]
  responding: boolean
  generationStatus: string | null
  copiedMessageId: string | null
  error: string | null
  onCopyQuestion: (message: ChatMessage) => void
  onPanelToggle: (element: HTMLDetailsElement, open: boolean) => void
  onDismissError: () => void
}) {
  const lastMessageId = messages.at(-1)?.id
  const visibleMessages = messages.filter((message) => (
    message.content
    || message.reasoningContent
    || message.thinkingSteps?.length
    || message.tools?.length
    || message.citations?.length
    || message.reasoning
    || message.cancelled
    || (responding && message.id === lastMessageId)
  ))

  return (
    <section className="conversation" aria-label="对话内容" aria-live="polite">
      {visibleMessages.map((message) => (
        <div className={`message-row message-${message.role}`} key={message.id}>
          {message.role === 'assistant' && (
            <span className="message-avatar" aria-hidden="true"><RobotOutlined /></span>
          )}
          <div className="message-stack">
            <div className="message-content">
              {message.role === 'assistant'
                && message.thinkingSteps
                && message.thinkingSteps.length > 0
                && (
                <ThinkingProcessPanel
                  steps={message.thinkingSteps}
                  streaming={responding && message.id === lastMessageId}
                  onToggle={onPanelToggle}
                />
              )}
              {message.role === 'assistant' ? (
                message.content && <div className="markdown-content">
                  <ReactMarkdown
                    remarkPlugins={[remarkGfm]}
                    components={{
                      a: ({ node: _node, ...props }) => (
                        <a {...props} target="_blank" rel="noreferrer" />
                      ),
                    }}
                  >
                    {message.content}
                  </ReactMarkdown>
                </div>
              ) : (
                <Text>{message.content}</Text>
              )}
              {message.role === 'assistant' && message.reasoning && (
                <ReasoningPanel reasoning={message.reasoning} onToggle={onPanelToggle} />
              )}
              {message.role === 'assistant' && message.cancelled && (
                <Text className="message-cancelled">回答已终止</Text>
              )}
              {message.role === 'assistant'
                && responding
                && message.id === lastMessageId
                && !message.cancelled
                && (
                <div className="message-generation-status" role="status" aria-live="polite">
                  <LoadingOutlined spin />
                  <Text>{generationStatus ?? '正在准备回答'}</Text>
                </div>
              )}
            </div>
            <div className="message-meta">
              <time dateTime={message.createdAt}>{formatMessageTime(message.createdAt)}</time>
              {message.role === 'assistant' && message.usage && (
                <span className="message-token-usage">
                  {message.usage.totalTokens} Token
                  <span>输入 {message.usage.promptTokens}</span>
                  <span>输出 {message.usage.completionTokens}</span>
                </span>
              )}
              {message.role === 'user' && (
                <Tooltip title={copiedMessageId === message.id ? '已复制' : '复制问题'}>
                  <Button
                    className="message-copy-button"
                    type="text"
                    size="small"
                    icon={copiedMessageId === message.id ? <CheckOutlined /> : <CopyOutlined />}
                    aria-label={copiedMessageId === message.id ? '问题已复制' : '复制问题'}
                    onClick={() => onCopyQuestion(message)}
                  />
                </Tooltip>
              )}
            </div>
          </div>
        </div>
      ))}
      {error && (
        <Alert
          className="chat-error"
          type="error"
          showIcon
          title={error}
          closable={{ onClose: onDismissError }}
        />
      )}
    </section>
  )
}
