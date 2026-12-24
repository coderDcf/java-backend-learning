import { useCallback, useEffect, useLayoutEffect, useRef, useState, type UIEvent } from 'react'
import { Alert, Button, Empty, Flex, Input, Popconfirm, Select, Spin, Tooltip, Typography } from 'antd'
import ReactMarkdown from 'react-markdown'
import remarkGfm from 'remark-gfm'
import {
  BookOutlined,
  BulbOutlined,
  CheckOutlined,
  CheckCircleOutlined,
  CloseOutlined,
  CloseCircleOutlined,
  CompassOutlined,
  CopyOutlined,
  DatabaseOutlined,
  DeleteOutlined,
  DownOutlined,
  HistoryOutlined,
  LoadingOutlined,
  MenuFoldOutlined,
  PlusOutlined,
  ReloadOutlined,
  RightOutlined,
  RobotOutlined,
  SearchOutlined,
  SendOutlined,
  StopOutlined,
  ToolOutlined,
  ThunderboltOutlined,
  UserOutlined,
} from '@ant-design/icons'
import { cancelAssistantMessage, streamAssistantMessage } from '../api/chat'
import type { ToolExecutionDetails, ToolExecutionStatus } from '../api/toolExecution'
import type { TokenUsageDetails } from '../api/tokenUsage'
import type { KnowledgeSearchResult } from '../api/knowledge'
import type {
  KnowledgeTraceDetails,
  ReasoningTraceDetails,
  ThinkingStepDetails,
} from '../api/reasoning'
import {
  deleteConversation,
  getConversationMessages,
  getConversations,
  type ConversationSummary,
} from '../api/history'
import { createCompactId } from '../utils/ids'
import { getToolDisplayName } from '../utils/toolLabels'
import { useAgentWorkspace } from '../contexts/AgentWorkspaceContext'
import { useAuth } from '../contexts/AuthContext'
import { BlurText } from './BlurText'
import ElectricBorder from './ElectricBorder'
import GlowCursor from './GlowCursor'

const { Paragraph, Text, Title } = Typography
const ACTIVE_SESSION_KEY = 'lol-guide-assistant.session-id'

interface ChatMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  taskId: string
  createdAt: string
  usage?: TokenUsageDetails | null
  tools?: ToolActivity[]
  citations?: KnowledgeSearchResult[]
  reasoning?: ReasoningTraceDetails | null
  reasoningContent?: string | null
  thinkingSteps?: ThinkingStepDetails[]
  cancelled?: boolean
}

interface ActiveTurn {
  agentId: number
  sessionId: string
  taskId: string
  assistantId: string
  controller: AbortController
}

type ToolActivity = ToolExecutionDetails

function formatReasoningDuration(value: number): string {
  return value < 1000 ? `${value} ms` : `${(value / 1000).toFixed(1)} s`
}

function appendReasoningThinkingStep(
  current: ThinkingStepDetails[] | undefined,
  delta: string,
): ThinkingStepDetails[] {
  const steps = [...(current ?? [])]
  const last = steps.at(-1)
  if (last?.type === 'REASONING') {
    steps[steps.length - 1] = { ...last, content: (last.content ?? '') + delta }
    return steps
  }
  steps.push({
    id: `reasoning-${steps.length + 1}`,
    type: 'REASONING',
    status: 'SUCCESS',
    title: '模型思考',
    content: delta,
    tool: null,
    knowledge: null,
    citations: [],
  })
  return steps
}

function upsertKnowledgeThinkingStep(
  current: ThinkingStepDetails[] | undefined,
  knowledge: KnowledgeTraceDetails,
): ThinkingStepDetails[] {
  const steps = [...(current ?? [])]
  const index = steps.findIndex((step) => step.type === 'KNOWLEDGE' && step.id === knowledge.id)
  const next: ThinkingStepDetails = {
    id: knowledge.id,
    type: 'KNOWLEDGE',
    status: knowledge.status,
    title: '查询知识库',
    content: null,
    tool: null,
    knowledge,
    citations: index < 0 ? [] : steps[index].citations,
  }
  if (index < 0) steps.push(next)
  else steps[index] = next
  return steps
}

function appendThinkingCitation(
  current: ThinkingStepDetails[] | undefined,
  citation: KnowledgeSearchResult,
): ThinkingStepDetails[] {
  const steps = [...(current ?? [])]
  for (let index = steps.length - 1; index >= 0; index -= 1) {
    const step = steps[index]
    if (step.type !== 'KNOWLEDGE') continue
    if (step.citations.some((item) => item.chunkId === citation.chunkId)) return steps
    steps[index] = { ...step, citations: [...step.citations, citation] }
    break
  }
  return steps
}

function upsertToolThinkingStep(
  current: ThinkingStepDetails[] | undefined,
  tool: ToolExecutionDetails,
): ThinkingStepDetails[] {
  const steps = [...(current ?? [])]
  const id = `tool-${tool.id}`
  const index = steps.findIndex((step) => step.type === 'TOOL' && step.id === id)
  const next: ThinkingStepDetails = {
    id,
    type: 'TOOL',
    status: tool.status,
    title: getToolDisplayName(tool.name),
    content: null,
    tool,
    knowledge: null,
    citations: [],
  }
  if (index < 0) steps.push(next)
  else steps[index] = next
  return steps
}

function ThinkingProcessPanel({
  steps,
  streaming,
  onToggle,
}: {
  steps: ThinkingStepDetails[]
  streaming: boolean
  onToggle: (element: HTMLDetailsElement, open: boolean) => void
}) {
  const bodyRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (streaming && bodyRef.current) {
      bodyRef.current.scrollTop = bodyRef.current.scrollHeight
    }
  }, [steps, streaming])

  return (
    <details
      className="thinking-process-panel"
      open={streaming || undefined}
      onToggle={(event) => onToggle(event.currentTarget, event.currentTarget.open)}
    >
      <summary>
        <span className="thinking-process-icon">
          {streaming ? <LoadingOutlined spin /> : <BulbOutlined />}
        </span>
        <span>{streaming ? '正在思考' : '思考过程'}</span>
        <span>{steps.length} 个步骤</span>
        <RightOutlined />
      </summary>
      <div ref={bodyRef} className="thinking-process-content">
        {steps.map((step) => (
          <div className={`thinking-step is-${step.type.toLowerCase()}`} key={step.id}>
            <span className="thinking-step-marker">
              {step.type === 'KNOWLEDGE' && <DatabaseOutlined />}
              {step.type === 'TOOL' && <ToolOutlined />}
              {step.type === 'REASONING' && <BulbOutlined />}
            </span>
            <div className="thinking-step-main">
              {step.type === 'REASONING' && (
                <>
                  <Text strong>{step.title}</Text>
                  <div className="thinking-reasoning-text">{step.content}</div>
                </>
              )}
              {step.type === 'KNOWLEDGE' && step.knowledge && (
                <KnowledgeThinkingStep step={step} onToggle={onToggle} />
              )}
              {step.type === 'TOOL' && step.tool && (
                <ToolExecutionPanel tool={step.tool} onToggle={onToggle} />
              )}
            </div>
          </div>
        ))}
      </div>
    </details>
  )
}

function KnowledgeThinkingStep({
  step,
  onToggle,
}: {
  step: ThinkingStepDetails
  onToggle: (element: HTMLDetailsElement, open: boolean) => void
}) {
  const knowledge = step.knowledge!
  const status = knowledge.status === 'RUNNING'
    ? '查询中'
    : knowledge.status === 'FAILED' ? '查询失败' : `命中 ${knowledge.resultCount} 个片段`
  return (
    <div className="thinking-knowledge-step">
      <div className="thinking-step-heading">
        <Text strong>查询知识库</Text>
        <span className={`thinking-step-status is-${knowledge.status.toLowerCase()}`}>{status}</span>
      </div>
      <Text code>{knowledge.query}</Text>
      {knowledge.durationMs !== null && (
        <Text type="secondary">{formatReasoningDuration(knowledge.durationMs)}</Text>
      )}
      {knowledge.errorMessage && <Text type="danger">{knowledge.errorMessage}</Text>}
      {step.citations.map((citation, index) => (
        <details
          className="thinking-citation"
          key={citation.chunkId}
          onToggle={(event) => onToggle(event.currentTarget, event.currentTarget.open)}
        >
          <summary>
            <span>{index + 1}</span>
            <span>{citation.fileName}</span>
            <span>{(citation.score * 100).toFixed(0)}%</span>
            <RightOutlined />
          </summary>
          <Paragraph>{citation.excerpt}</Paragraph>
        </details>
      ))}
    </div>
  )
}

function ReasoningPanel({
  reasoning,
  onToggle,
}: {
  reasoning: ReasoningTraceDetails
  onToggle: (element: HTMLDetailsElement, open: boolean) => void
}) {
  return (
    <details
      className="reasoning-panel"
      onToggle={(event) => onToggle(event.currentTarget, event.currentTarget.open)}
    >
      <summary>
        <span className="reasoning-panel-icon"><BulbOutlined /></span>
        <span>回答依据</span>
        <span>{reasoning.model}</span>
        <RightOutlined />
      </summary>
      <div className="reasoning-panel-body">
        <Paragraph>{reasoning.summary}</Paragraph>
        <dl>
          <div><dt>模型</dt><dd>{reasoning.model}</dd></div>
          <div><dt>响应耗时</dt><dd>{formatReasoningDuration(reasoning.durationMs)}</dd></div>
          <div><dt>知识片段</dt><dd>{reasoning.citationCount}</dd></div>
          <div><dt>工具调用</dt><dd>{reasoning.toolCount}</dd></div>
        </dl>
      </div>
    </details>
  )
}

const STARTERS = [
  {
    icon: <UserOutlined />,
    title: '能力概览',
    prompt: '你能帮助我完成哪些任务？请简要介绍你的能力范围。',
    tone: 'blue',
  },
  {
    icon: <ThunderboltOutlined />,
    title: '任务拆解',
    prompt: '请说明你会如何把一个复杂任务拆解成可执行的步骤。',
    tone: 'red',
  },
  {
    icon: <CompassOutlined />,
    title: '工作方式',
    prompt: '请介绍你的工作方式，以及我怎样提供信息能获得更好的结果。',
    tone: 'green',
  },
  {
    icon: <BookOutlined />,
    title: '开始协作',
    prompt: '请先简要介绍自己，然后等待我提供具体任务。',
    tone: 'gold',
  },
] as const

function activeSessionKey(userId: number, agentId: number): string {
  return `${ACTIVE_SESSION_KEY}.${userId}.${agentId}`
}

function getActiveSessionId(userId: number, agentId: number): string {
  const key = activeSessionKey(userId, agentId)
  const existing = sessionStorage.getItem(key)
  if (existing) return existing
  const sessionId = createCompactId()
  sessionStorage.setItem(key, sessionId)
  return sessionId
}

function formatTime(value: string): string {
  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(new Date(value))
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

async function writeClipboardText(content: string): Promise<void> {
  if (navigator.clipboard) {
    try {
      await navigator.clipboard.writeText(content)
      return
    } catch {
      // Fall back for browsers that expose Clipboard API but deny direct access.
    }
  }

  const textArea = document.createElement('textarea')
  textArea.value = content
  textArea.style.position = 'fixed'
  textArea.style.opacity = '0'
  document.body.appendChild(textArea)
  textArea.select()
  const copied = document.execCommand('copy')
  textArea.remove()
  if (!copied) throw new Error('复制失败')
}

function toolStatusLabel(status: ToolExecutionStatus): string {
  if (status === 'SUCCESS') return '执行成功'
  if (status === 'FAILED') return '执行失败'
  return '执行中'
}

function toolStatusClass(status: ToolExecutionStatus): string {
  if (status === 'SUCCESS') return 'completed'
  if (status === 'FAILED') return 'failed'
  return 'running'
}

function formatToolPayload(value: string | null): string {
  if (!value) return '暂无数据'
  try {
    return JSON.stringify(JSON.parse(value), null, 2)
  } catch {
    return value
  }
}

function formatToolStartedAt(value: string): string {
  return new Intl.DateTimeFormat('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  }).format(new Date(value))
}

interface ToolExecutionPanelProps {
  tool: ToolActivity
  onToggle: (element: HTMLDetailsElement, open: boolean) => void
}

function ToolExecutionPanel({ tool, onToggle }: ToolExecutionPanelProps) {
  const [open, setOpen] = useState(false)

  return (
    <details
      className={`tool-activity tool-activity-${toolStatusClass(tool.status)}`}
      open={open}
      onToggle={(event) => {
        const nextOpen = event.currentTarget.open
        setOpen(nextOpen)
        onToggle(event.currentTarget, nextOpen)
      }}
    >
      <summary className="tool-activity-summary">
        <span className="tool-activity-icon" aria-hidden="true">
          {tool.status === 'RUNNING' && <LoadingOutlined spin />}
          {tool.status === 'SUCCESS' && <CheckCircleOutlined />}
          {tool.status === 'FAILED' && <CloseCircleOutlined />}
        </span>
        <ToolOutlined aria-hidden="true" />
        <span className="tool-activity-name">{getToolDisplayName(tool.name)}</span>
        <span className="tool-activity-status">{toolStatusLabel(tool.status)}</span>
        <span className="tool-activity-duration">
          {tool.durationMs === null ? '等待结果' : `${tool.durationMs} ms`}
        </span>
        <RightOutlined className="tool-activity-chevron" aria-hidden="true" />
      </summary>
      <div className="tool-activity-details">
        <dl className="tool-activity-meta">
          <div><dt>工具标识</dt><dd>{tool.name}</dd></div>
          <div><dt>调用来源</dt><dd>{tool.sourceType}</dd></div>
          <div><dt>开始时间</dt><dd>{formatToolStartedAt(tool.startedAt)}</dd></div>
          <div><dt>执行耗时</dt><dd>{tool.durationMs === null ? '执行中' : `${tool.durationMs} ms`}</dd></div>
        </dl>
        <div className="tool-activity-payload">
          <span>请求参数</span>
          <pre>{formatToolPayload(tool.request)}</pre>
        </div>
        <div className="tool-activity-payload">
          <span>{tool.status === 'FAILED' ? '错误信息' : '执行结果'}</span>
          <pre>{formatToolPayload(tool.response)}</pre>
        </div>
      </div>
    </details>
  )
}

export function ChatHome() {
  const { user } = useAuth()
  const {
    activeAgents,
    selectedAgent,
    loading: agentsLoading,
    error: agentError,
    selectAgent,
  } = useAgentWorkspace()
  const selectedAgentId = selectedAgent?.id ?? null
  const userId = user?.id ?? 0
  const [draft, setDraft] = useState('')
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [responding, setResponding] = useState(false)
  const [stopping, setStopping] = useState(false)
  const [generationStatus, setGenerationStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [historyError, setHistoryError] = useState<string | null>(null)
  const [sessionId, setSessionId] = useState('')
  const [conversationTitle, setConversationTitle] = useState('')
  const [history, setHistory] = useState<ConversationSummary[]>([])
  const [historyLoading, setHistoryLoading] = useState(false)
  const [historyLoadingMore, setHistoryLoadingMore] = useState(false)
  const [historyPage, setHistoryPage] = useState(0)
  const [historyHasMore, setHistoryHasMore] = useState(true)
  const [openingSessionId, setOpeningSessionId] = useState<string | null>(null)
  const [deletingSessionId, setDeletingSessionId] = useState<string | null>(null)
  const [historyQuery, setHistoryQuery] = useState('')
  const [historyOpen, setHistoryOpen] = useState(false)
  const [copiedMessageId, setCopiedMessageId] = useState<string | null>(null)
  const [showScrollToBottom, setShowScrollToBottom] = useState(false)
  const activeRequest = useRef<AbortController | null>(null)
  const activeTurn = useRef<ActiveTurn | null>(null)
  const historyLoadVersion = useRef(0)
  const copyResetTimer = useRef<number | null>(null)
  const chatCanvasRef = useRef<HTMLDivElement | null>(null)
  const keepChatPinnedToBottom = useRef(true)

  const loadHistory = useCallback(async (page = 1, append = false) => {
    if (selectedAgentId === null) {
      setHistory([])
      setHistoryLoading(false)
      setHistoryLoadingMore(false)
      setHistoryPage(0)
      setHistoryHasMore(false)
      return
    }
    const version = ++historyLoadVersion.current
    append ? setHistoryLoadingMore(true) : setHistoryLoading(true)
    setHistoryError(null)
    try {
      const result = await getConversations(selectedAgentId, page, 20)
      if (version === historyLoadVersion.current) {
        setHistory((current) => {
          if (!append) return result.items
          const existingIds = new Set(current.map((session) => session.sessionId))
          return [...current, ...result.items.filter((session) => !existingIds.has(session.sessionId))]
        })
        setHistoryPage(result.page)
        setHistoryHasMore(result.hasMore)
      }
    } catch (loadError) {
      if (version === historyLoadVersion.current) {
        setHistoryError(loadError instanceof Error ? loadError.message : '历史对话加载失败')
      }
    } finally {
      if (version === historyLoadVersion.current) {
        setHistoryLoading(false)
        setHistoryLoadingMore(false)
      }
    }
  }, [selectedAgentId])

  const loadMoreHistory = useCallback(() => {
    if (historyLoading || historyLoadingMore || !historyHasMore) return
    void loadHistory(historyPage + 1, true)
  }, [historyHasMore, historyLoading, historyLoadingMore, historyPage, loadHistory])

  useEffect(() => {
    historyLoadVersion.current += 1
    activeRequest.current?.abort()
    activeRequest.current = null
    activeTurn.current = null
    setMessages([])
    setConversationTitle('')
    setDraft('')
    setError(null)
    setHistory([])
    setHistoryPage(0)
    setHistoryHasMore(true)
    setHistoryLoadingMore(false)
    setHistoryError(null)
    setHistoryOpen(false)
    setResponding(false)
    setStopping(false)
    setGenerationStatus(null)
    setShowScrollToBottom(false)
    keepChatPinnedToBottom.current = true
    setSessionId(selectedAgentId === null || userId === 0 ? '' : getActiveSessionId(userId, selectedAgentId))
  }, [selectedAgentId, userId])

  useEffect(() => {
    void loadHistory()
  }, [loadHistory])

  useEffect(() => () => {
    activeRequest.current?.abort()
    activeTurn.current = null
    if (copyResetTimer.current !== null) window.clearTimeout(copyResetTimer.current)
  }, [])

  useLayoutEffect(() => {
    const canvas = chatCanvasRef.current
    if (!canvas || messages.length === 0) {
      setShowScrollToBottom(false)
      return
    }
    if (keepChatPinnedToBottom.current) {
      canvas.scrollTop = canvas.scrollHeight
      setShowScrollToBottom(false)
    }
  }, [messages, responding, sessionId])

  const updateChatScrollPosition = useCallback(() => {
    const canvas = chatCanvasRef.current
    if (!canvas) return
    const distanceToBottom = canvas.scrollHeight - canvas.scrollTop - canvas.clientHeight
    const atBottom = distanceToBottom <= 48
    keepChatPinnedToBottom.current = atBottom
    setShowScrollToBottom(messages.length > 0 && !atBottom)
  }, [messages.length])

  const scrollChatToBottom = useCallback((behavior: ScrollBehavior = 'smooth') => {
    const canvas = chatCanvasRef.current
    if (!canvas) return
    keepChatPinnedToBottom.current = true
    setShowScrollToBottom(false)
    canvas.scrollTo({ top: canvas.scrollHeight, behavior })
  }, [])

  const keepToolPanelVisible = useCallback((element: HTMLDetailsElement, open: boolean) => {
    window.requestAnimationFrame(() => {
      const canvas = chatCanvasRef.current
      if (!canvas) return

      const canvasRect = canvas.getBoundingClientRect()
      const target = open ? element : element.querySelector('summary')
      if (!target) return

      const targetRect = target.getBoundingClientRect()
      const viewportTop = canvasRect.top + 12
      const viewportBottom = canvasRect.bottom - 12

      if (targetRect.bottom > viewportBottom) {
        canvas.scrollBy({ top: targetRect.bottom - viewportBottom })
      } else if (targetRect.top < viewportTop) {
        canvas.scrollBy({ top: targetRect.top - viewportTop })
      }
    })
  }, [])

  const submit = async (value = draft) => {
    const content = value.trim()
    if (!content || responding || selectedAgentId === null || !sessionId) return

    const taskId = createCompactId()
    const assistantId = `${taskId}:assistant`
    const createdAt = new Date().toISOString()
    setMessages((current) => [
      ...current,
      { id: `${taskId}:user`, role: 'user', content, taskId, createdAt },
      { id: assistantId, role: 'assistant', content: '', reasoningContent: '', taskId, createdAt },
    ])
    if (!conversationTitle) setConversationTitle(content)
    setDraft('')
    setError(null)
    setResponding(true)
    setGenerationStatus('正在连接模型')
    keepChatPinnedToBottom.current = true
    setShowScrollToBottom(false)

    const controller = new AbortController()
    activeRequest.current = controller
    activeTurn.current = {
      agentId: selectedAgentId,
      sessionId,
      taskId,
      assistantId,
      controller,
    }

    try {
      await streamAssistantMessage(content, {
        agentId: selectedAgentId,
        signal: controller.signal,
        sessionId,
        taskId,
        onDelta: (delta) => {
          setGenerationStatus('正在生成回答')
          setMessages((current) => current.map((message) => (
            message.id === assistantId
              ? { ...message, content: message.content + delta }
              : message
          )))
        },
        onReasoningDelta: (delta) => {
          setGenerationStatus('正在思考')
          setMessages((current) => current.map((message) => (
            message.id === assistantId
              ? {
                  ...message,
                  reasoningContent: (message.reasoningContent ?? '') + delta,
                  thinkingSteps: appendReasoningThinkingStep(message.thinkingSteps, delta),
                }
              : message
          )))
        },
        onToolEvent: (event) => {
          if (!event.tool) return
          const nextTool = event.tool
          setGenerationStatus(event.type === 'tool.started'
            ? `正在调用 ${getToolDisplayName(nextTool.name)}`
            : '正在整理工具结果')
          setMessages((current) => current.map((message) => {
            if (message.id !== assistantId) return message

            const tools = message.tools ?? []
            const existingIndex = tools.findIndex((tool) => (
              tool.id === nextTool.id
            ))
            const nextTools = existingIndex < 0
              ? [...tools, nextTool]
              : tools.map((tool, index) => index === existingIndex ? nextTool : tool)
            return {
              ...message,
              tools: nextTools,
              thinkingSteps: upsertToolThinkingStep(message.thinkingSteps, nextTool),
            }
          }))
        },
        onUsage: (usage) => {
          setGenerationStatus('正在完成回答')
          setMessages((current) => current.map((message) => (
            message.id === assistantId ? { ...message, usage } : message
          )))
        },
        onCitation: (citation) => {
          setMessages((current) => current.map((message) => {
            if (message.id !== assistantId) return message
            const citations = message.citations ?? []
            if (citations.some((item) => item.chunkId === citation.chunkId)) return message
            return {
              ...message,
              citations: [...citations, citation],
              thinkingSteps: appendThinkingCitation(message.thinkingSteps, citation),
            }
          }))
        },
        onKnowledgeEvent: (event) => {
          if (!event.knowledge) return
          setGenerationStatus(event.type === 'knowledge.started'
            ? '正在检索知识库'
            : '正在整理知识信息')
          setMessages((current) => current.map((message) => (
            message.id === assistantId
              ? {
                  ...message,
                  thinkingSteps: upsertKnowledgeThinkingStep(
                    message.thinkingSteps,
                    event.knowledge!,
                  ),
                }
              : message
          )))
        },
        onReasoning: (reasoning) => {
          setGenerationStatus('正在完成回答')
          setMessages((current) => current.map((message) => (
            message.id === assistantId
              ? {
                  ...message,
                  reasoning,
                  reasoningContent: reasoning.content ?? message.reasoningContent,
                  thinkingSteps: reasoning.steps.length > 0
                    ? reasoning.steps
                    : message.thinkingSteps,
                }
              : message
          )))
        },
      })
    } catch (requestError) {
      if (!(requestError instanceof DOMException && requestError.name === 'AbortError')) {
        setError(requestError instanceof Error ? requestError.message : '对话请求失败，请稍后重试')
        setMessages((current) => current.filter((message) => (
          message.id !== assistantId
          || message.content.length > 0
          || Boolean(message.reasoningContent)
          || Boolean(message.thinkingSteps?.length)
        )))
      }
    } finally {
      if (activeRequest.current === controller) activeRequest.current = null
      if (activeTurn.current?.controller === controller) activeTurn.current = null
      setResponding(false)
      setStopping(false)
      setGenerationStatus(null)
      void loadHistory()
    }
  }

  const stopGeneration = async () => {
    const turn = activeTurn.current
    if (turn === null || stopping) return

    setStopping(true)
    setGenerationStatus('正在终止回答')
    const cancellation = cancelAssistantMessage(turn.agentId, turn.sessionId, turn.taskId)
    turn.controller.abort()
    setMessages((current) => current.map((message) => (
      message.id === turn.assistantId
        ? {
            ...message,
            content: message.content || '回答在生成内容前已终止。',
            cancelled: true,
          }
        : message
    )))

    try {
      await cancellation
    } catch (cancelError) {
      setError(cancelError instanceof Error ? cancelError.message : '模型终止请求失败')
    } finally {
      setStopping(false)
    }
  }

  const openConversation = async (session: ConversationSummary) => {
    if (selectedAgentId === null) return
    setOpeningSessionId(session.sessionId)
    setHistoryError(null)
    try {
      const storedMessages = await getConversationMessages(selectedAgentId, session.sessionId)
      setMessages(storedMessages.map((message) => ({
        id: `stored:${message.id}`,
        role: message.role === 'ASSISTANT' ? 'assistant' : 'user',
        content: message.content,
        taskId: message.taskId,
        createdAt: message.createdAt,
        usage: message.usage,
        tools: message.tools,
        citations: message.citations,
        reasoning: message.reasoning,
        reasoningContent: message.reasoning?.content,
        thinkingSteps: message.reasoning?.steps,
      })))
      setConversationTitle(session.title)
      setSessionId(session.sessionId)
      keepChatPinnedToBottom.current = true
      setShowScrollToBottom(false)
      sessionStorage.setItem(activeSessionKey(userId, selectedAgentId), session.sessionId)
      setDraft('')
      setError(null)
      setHistoryOpen(false)
    } catch (loadError) {
      setHistoryError(loadError instanceof Error ? loadError.message : '历史消息加载失败')
    } finally {
      setOpeningSessionId(null)
    }
  }

  const startNewConversation = () => {
    if (selectedAgentId === null) return
    activeRequest.current?.abort()
    activeRequest.current = null
    setMessages([])
    setConversationTitle('')
    setDraft('')
    setError(null)
    setResponding(false)
    setGenerationStatus(null)
    setHistoryOpen(false)
    keepChatPinnedToBottom.current = true
    setShowScrollToBottom(false)
    const nextSessionId = createCompactId()
    sessionStorage.setItem(activeSessionKey(userId, selectedAgentId), nextSessionId)
    setSessionId(nextSessionId)
    void loadHistory()
  }

  const deleteHistoryConversation = async (session: ConversationSummary) => {
    if (deletingSessionId !== null || responding || selectedAgentId === null) return

    setDeletingSessionId(session.sessionId)
    setHistoryError(null)
    try {
      await deleteConversation(selectedAgentId, session.sessionId)
      setHistory((current) => current.filter((item) => item.sessionId !== session.sessionId))
      if (session.sessionId === sessionId) startNewConversation()
    } catch (deleteError) {
      setHistoryError(deleteError instanceof Error ? deleteError.message : '历史对话删除失败')
    } finally {
      setDeletingSessionId(null)
    }
  }

  const showWelcome = messages.length === 0
  const activeSessionInHistory = history.some((session) => session.sessionId === sessionId)
  const historyWithActiveSession = responding && sessionId && !activeSessionInHistory
    ? [{
        sessionId,
        title: conversationTitle || '新对话',
        messageCount: messages.length,
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString(),
      }, ...history]
    : history
  const filteredHistory = historyWithActiveSession.filter((session) => (
    session.title.toLocaleLowerCase()
      .includes(historyQuery.trim().toLocaleLowerCase())
  ))

  const handleHistoryScroll = useCallback((event: UIEvent<HTMLDivElement>) => {
    const element = event.currentTarget
    if (element.scrollHeight - element.scrollTop - element.clientHeight <= 80) {
      loadMoreHistory()
    }
  }, [loadMoreHistory])

  const copyQuestion = async (message: ChatMessage) => {
    try {
      await writeClipboardText(message.content)
      setCopiedMessageId(message.id)
      if (copyResetTimer.current !== null) window.clearTimeout(copyResetTimer.current)
      copyResetTimer.current = window.setTimeout(() => setCopiedMessageId(null), 1600)
    } catch {
      setCopiedMessageId(null)
    }
  }

  return (
    <main className="chat-home">
      <div className={`chat-workspace${historyOpen ? ' history-open' : ''}`}>
        <button
          className="history-backdrop"
          type="button"
          aria-label="关闭历史对话"
          onClick={() => setHistoryOpen(false)}
        />

        <aside className="history-panel" aria-label="历史对话">
          <header className="history-panel-header">
            <div>
              <span className="history-panel-mark"><HistoryOutlined /></span>
              <div>
                <Text strong>历史对话</Text>
                <Text>{historyLoading ? '正在同步' : `已加载 ${historyWithActiveSession.length} 个会话`}</Text>
              </div>
            </div>
            <Tooltip title="关闭历史">
              <Button
                className="history-panel-close"
                type="text"
                icon={<CloseOutlined />}
                aria-label="关闭历史对话"
                onClick={() => setHistoryOpen(false)}
              />
            </Tooltip>
          </header>

          <Button
            className="history-new-button"
            type="primary"
            icon={<PlusOutlined />}
            disabled={selectedAgentId === null}
            onClick={startNewConversation}
          >
            新对话
          </Button>

          <Input
            className="history-search"
            allowClear
            prefix={<SearchOutlined />}
            placeholder="搜索历史对话"
            aria-label="搜索历史对话"
            value={historyQuery}
            onChange={(event) => setHistoryQuery(event.target.value)}
          />

          <div className="history-list-heading">
            <Text>最近</Text>
            <Tooltip title="刷新历史">
              <Button
                type="text"
                icon={<ReloadOutlined spin={historyLoading} />}
                aria-label="刷新历史对话"
                onClick={() => void loadHistory()}
              />
            </Tooltip>
          </div>

          {historyError && (
            <Alert
              className="chat-history-error"
              type="error"
              showIcon
              title={historyError}
            />
          )}

          {historyLoading && historyWithActiveSession.length === 0 ? (
            <Flex className="chat-history-loading" align="center" justify="center"><Spin /></Flex>
          ) : filteredHistory.length === 0 ? (
            <Empty
              image={Empty.PRESENTED_IMAGE_SIMPLE}
              description={historyQuery ? '没有匹配的对话' : '开始第一次对话吧'}
            />
          ) : (
            <div className="history-panel-list" onScroll={handleHistoryScroll}>
              {filteredHistory.map((session) => {
                const generating = responding && session.sessionId === sessionId
                return (
                <div
                  key={session.sessionId}
                  className={`history-panel-row${session.sessionId === sessionId && messages.length > 0 ? ' is-active' : ''}${generating ? ' is-loading' : ''}`}
                >
                  <button
                    type="button"
                    className="history-panel-open"
                    disabled={responding || openingSessionId !== null || deletingSessionId !== null}
                    onClick={() => void openConversation(session)}
                  >
                    <span className="history-panel-row-main">
                      <span className="history-panel-row-title">
                        {(generating || openingSessionId === session.sessionId) && <LoadingOutlined spin />}
                        {session.title}
                      </span>
                      {generating && (
                        <span className="history-panel-row-preview">
                          {generationStatus ?? '正在生成回答'}
                        </span>
                      )}
                    </span>
                    <span className="history-panel-row-time">
                      {generating ? '生成中' : formatTime(session.updatedAt)}
                    </span>
                  </button>
                  <Popconfirm
                    title="删除这个对话？"
                    description="消息和工具调用记录将永久删除。"
                    okText="删除"
                    cancelText="取消"
                    okButtonProps={{ danger: true }}
                    placement="right"
                    onConfirm={() => deleteHistoryConversation(session)}
                  >
                    <Tooltip title="删除对话">
                      <Button
                        className="history-delete-button"
                        type="text"
                        danger
                        icon={<DeleteOutlined />}
                        loading={deletingSessionId === session.sessionId}
                        disabled={responding || deletingSessionId !== null}
                        aria-label={`删除对话：${session.title}`}
                      />
                    </Tooltip>
                  </Popconfirm>
                </div>
                )
              })}
              {historyLoadingMore && (
                <div className="history-load-more" role="status">
                  <LoadingOutlined spin />
                  <Text>正在加载更多</Text>
                </div>
              )}
            </div>
          )}
        </aside>

        <section className="chat-stage">
          <header className="chat-stage-header">
            <Tooltip title="历史对话">
              <Button
                className="history-mobile-trigger"
                type="text"
                icon={<MenuFoldOutlined />}
                aria-label="打开历史对话"
                onClick={() => setHistoryOpen(true)}
              />
            </Tooltip>
            <div className="chat-stage-title">
              <Text strong>{conversationTitle || '新对话'}</Text>
              <Text>{selectedAgent?.name ?? '请选择 Agent'}</Text>
            </div>
            <Select
              className="chat-agent-select"
              value={selectedAgentId ?? undefined}
              loading={agentsLoading}
              disabled={responding || activeAgents.length === 0}
              placeholder="选择 Agent"
              aria-label="选择 Agent"
              options={activeAgents.map((agent) => ({ value: agent.id, label: agent.name }))}
              onChange={selectAgent}
            />
            <span className={`assistant-online${selectedAgent ? '' : ' is-offline'}${responding ? ' is-working' : ''}`}>
              {responding
                ? <LoadingOutlined spin />
                : <span className="assistant-status-dot" />}
              {stopping ? '终止中' : responding ? '生成中' : selectedAgent ? '已选择' : '未选择'}
            </span>
          </header>

          <GlowCursor
            className="chat-glow-cursor"
            color="#5f8bff"
            intensity={1.3}
            trailWidth={3}
            linger={1.4}
            glow={1.2}
            clickBurst
            quality="high"
            theme="dark"
          >
            <div className="chat-glow-layout">
              <div
                className="chat-canvas"
                ref={chatCanvasRef}
                onScroll={updateChatScrollPosition}
              >
            {showWelcome ? (
              <section className="chat-welcome" aria-labelledby="chat-title">
                <div className="assistant-symbol" aria-hidden="true">
                  <RobotOutlined />
                  <span className="assistant-status" />
                </div>
                <Text className="welcome-kicker">当前 Agent</Text>
                <Title id="chat-title" level={1}>
                  {selectedAgent?.name ?? '选择一个 Agent'}
                </Title>
                {selectedAgent && (
                  <div className="welcome-agent-meta" aria-label="当前 Agent 配置">
                    <Text>{selectedAgent.slug}</Text>
                    <Text>{selectedAgent.modelName}</Text>
                  </div>
                )}
                <Paragraph className="welcome-copy">
                  {selectedAgent
                    ? selectedAgent.description ?? '该 Agent 未设置描述，可以直接输入任务开始对话。'
                    : '请先在 Agent 管理中启用一个 Agent。'}
                </Paragraph>

                {selectedAgent && (
                <div className="starter-grid" aria-label="常用对话开场">
                  {STARTERS.map((starter) => (
                    <button
                      className="starter-item"
                      key={starter.title}
                      type="button"
                      onClick={() => void submit(starter.prompt)}
                    >
                      <span className={`starter-icon starter-icon-${starter.tone}`}>{starter.icon}</span>
                      <span>
                        <Text strong>{starter.title}</Text>
                        <Text type="secondary">{starter.prompt}</Text>
                      </span>
                    </button>
                  ))}
                </div>
                )}

                {agentError && <Alert type="error" showIcon title={agentError} />}

              </section>
            ) : (
              <section className="conversation" aria-label="对话内容" aria-live="polite">
                {messages.filter((message) => (
                  message.content
                  || message.reasoningContent
                  || message.thinkingSteps?.length
                  || message.tools?.length
                  || message.citations?.length
                  || message.reasoning
                  || message.cancelled
                  || (responding && message.id === messages.at(-1)?.id)
                )).map((message) => (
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
                            streaming={responding && message.id === messages.at(-1)?.id}
                            onToggle={keepToolPanelVisible}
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
                          <ReasoningPanel
                            reasoning={message.reasoning}
                            onToggle={keepToolPanelVisible}
                          />
                        )}
                        {message.role === 'assistant' && message.cancelled && (
                          <Text className="message-cancelled">回答已终止</Text>
                        )}
                        {message.role === 'assistant'
                          && responding
                          && message.id === messages.at(-1)?.id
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
                              onClick={() => void copyQuestion(message)}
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
                    closable={{ onClose: () => setError(null) }}
                  />
                )}
              </section>
            )}
              </div>

              {showScrollToBottom && (
                <Tooltip title="滚动到最新消息" placement="left">
                  <Button
                    className="chat-scroll-bottom"
                    type="default"
                    shape="circle"
                    icon={<DownOutlined />}
                    aria-label="滚动到最新消息"
                    onClick={() => scrollChatToBottom()}
                  />
                </Tooltip>
              )}

              <div className="composer-wrap">
            <ElectricBorder
              className="composer-electric-border"
              color="#1677ff"
              glowColor="#69b1ff"
              speed={0.9}
              chaos={0.55}
              spread={0.45}
              thickness={1.2}
              strands={3}
              glow={0.65}
              intensity={0.9}
              arcs={0.8}
              flicker={0.35}
              borderRadius={18}
              theme="dark"
              interactive
              intro
            >
              <form
                className="chat-composer"
                onSubmit={(event) => {
                  event.preventDefault()
                  void submit()
                }}
              >
                {!draft && (
                  <BlurText
                    text="输入你的问题"
                    className="composer-blur-placeholder"
                    animateBy="letters"
                    direction="top"
                    delay={45}
                    duration={0.42}
                    blur={7}
                    distance={7}
                    decorative
                  />
                )}
                <Input.TextArea
                  autoSize={{ minRows: 2, maxRows: 5 }}
                  maxLength={2000}
                  aria-label="输入你的问题"
                  value={draft}
                  disabled={selectedAgentId === null}
                  onChange={(event) => setDraft(event.target.value)}
                  onKeyDown={(event) => {
                    if (event.key === 'Enter' && !event.shiftKey) {
                      event.preventDefault()
                      void submit()
                    }
                  }}
                />
                <Flex className="composer-actions" align="center" justify="flex-end">
                  {responding ? (
                    <Tooltip title="终止对话">
                      <Button
                        type="primary"
                        icon={<StopOutlined />}
                        loading={stopping}
                        aria-label="终止对话"
                        onClick={() => void stopGeneration()}
                      />
                    </Tooltip>
                  ) : (
                    <Tooltip title="发送消息">
                      <Button
                        type="primary"
                        htmlType="submit"
                        icon={<SendOutlined />}
                        aria-label="发送消息"
                        disabled={!draft.trim() || selectedAgentId === null}
                      />
                    </Tooltip>
                  )}
                </Flex>
              </form>
            </ElectricBorder>
            <Text type="secondary" className="composer-note">Agent 输出可能存在偏差，请核对关键信息。</Text>
              </div>
            </div>
          </GlowCursor>
        </section>
      </div>
    </main>
  )
}
