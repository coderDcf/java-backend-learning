import { useCallback, useEffect, useRef, useState } from 'react'
import { Alert, Button, Empty, Flex, Input, Spin, Tooltip, Typography } from 'antd'
import ReactMarkdown from 'react-markdown'
import remarkGfm from 'remark-gfm'
import {
  ApiOutlined,
  BookOutlined,
  BugOutlined,
  CloseOutlined,
  CodeOutlined,
  HistoryOutlined,
  MenuFoldOutlined,
  PlusOutlined,
  ReloadOutlined,
  RobotOutlined,
  SearchOutlined,
  SendOutlined,
  StopOutlined,
} from '@ant-design/icons'
import { streamAssistantMessage } from '../api/chat'
import {
  getConversationMessages,
  getConversations,
  type ConversationSummary,
} from '../api/history'
import { createCompactId } from '../utils/ids'
import { BlurText } from './BlurText'
import ElectricBorder from './ElectricBorder'
import GlowCursor from './GlowCursor'

const { Paragraph, Text, Title } = Typography
const ACTIVE_SESSION_KEY = 'java-learning-assistant.session-id'

interface ChatMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  taskId: string
}

const STARTERS = [
  {
    icon: <CodeOutlined />,
    title: '解释一段代码',
    prompt: '帮我解释 Spring Boot 中依赖注入的工作原理',
    tone: 'blue',
  },
  {
    icon: <BugOutlined />,
    title: '定位一个问题',
    prompt: 'Java 服务出现空指针异常时，应该怎样系统排查？',
    tone: 'red',
  },
  {
    icon: <ApiOutlined />,
    title: '设计后端接口',
    prompt: '帮我设计一个图书管理系统的 RESTful API',
    tone: 'green',
  },
  {
    icon: <BookOutlined />,
    title: '制定学习计划',
    prompt: '为我制定一份四周的 Spring Boot 入门学习计划',
    tone: 'gold',
  },
] as const

function getActiveSessionId(): string {
  const existing = sessionStorage.getItem(ACTIVE_SESSION_KEY)
  if (existing) return existing
  const sessionId = createCompactId()
  sessionStorage.setItem(ACTIVE_SESSION_KEY, sessionId)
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

export function ChatHome() {
  const [draft, setDraft] = useState('')
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [responding, setResponding] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [historyError, setHistoryError] = useState<string | null>(null)
  const [sessionId, setSessionId] = useState(getActiveSessionId)
  const [conversationTitle, setConversationTitle] = useState('')
  const [history, setHistory] = useState<ConversationSummary[]>([])
  const [historyLoading, setHistoryLoading] = useState(true)
  const [openingSessionId, setOpeningSessionId] = useState<string | null>(null)
  const [historyQuery, setHistoryQuery] = useState('')
  const [historyOpen, setHistoryOpen] = useState(false)
  const activeRequest = useRef<AbortController | null>(null)

  const loadHistory = useCallback(async () => {
    setHistoryLoading(true)
    setHistoryError(null)
    try {
      setHistory(await getConversations())
    } catch (loadError) {
      setHistoryError(loadError instanceof Error ? loadError.message : '历史对话加载失败')
    } finally {
      setHistoryLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadHistory()
  }, [loadHistory])

  useEffect(() => () => {
    activeRequest.current?.abort()
  }, [])

  const submit = async (value = draft) => {
    const content = value.trim()
    if (!content || responding) return

    const taskId = createCompactId()
    const assistantId = `${taskId}:assistant`
    setMessages((current) => [
      ...current,
      { id: `${taskId}:user`, role: 'user', content, taskId },
      { id: assistantId, role: 'assistant', content: '', taskId },
    ])
    if (!conversationTitle) setConversationTitle(content)
    setDraft('')
    setError(null)
    setResponding(true)

    const controller = new AbortController()
    activeRequest.current = controller

    try {
      await streamAssistantMessage(content, {
        signal: controller.signal,
        sessionId,
        taskId,
        onDelta: (delta) => {
          setMessages((current) => current.map((message) => (
            message.id === assistantId
              ? { ...message, content: message.content + delta }
              : message
          )))
        },
      })
    } catch (requestError) {
      if (!(requestError instanceof DOMException && requestError.name === 'AbortError')) {
        setError(requestError instanceof Error ? requestError.message : '对话请求失败，请稍后重试')
        setMessages((current) => current.filter((message) => (
          message.id !== assistantId || message.content.length > 0
        )))
      }
    } finally {
      if (activeRequest.current === controller) activeRequest.current = null
      setResponding(false)
      void loadHistory()
    }
  }

  const openConversation = async (session: ConversationSummary) => {
    setOpeningSessionId(session.sessionId)
    setHistoryError(null)
    try {
      const storedMessages = await getConversationMessages(session.sessionId)
      setMessages(storedMessages.map((message) => ({
        id: `stored:${message.id}`,
        role: message.role === 'ASSISTANT' ? 'assistant' : 'user',
        content: message.content,
        taskId: message.taskId,
      })))
      setConversationTitle(session.title)
      setSessionId(session.sessionId)
      sessionStorage.setItem(ACTIVE_SESSION_KEY, session.sessionId)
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
    activeRequest.current?.abort()
    activeRequest.current = null
    setMessages([])
    setConversationTitle('')
    setDraft('')
    setError(null)
    setResponding(false)
    setHistoryOpen(false)
    const nextSessionId = createCompactId()
    sessionStorage.setItem(ACTIVE_SESSION_KEY, nextSessionId)
    setSessionId(nextSessionId)
    void loadHistory()
  }

  const showWelcome = messages.length === 0
  const filteredHistory = history.filter((session) => (
    `${session.title} ${session.lastMessage}`.toLocaleLowerCase()
      .includes(historyQuery.trim().toLocaleLowerCase())
  ))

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
                <Text>{historyLoading ? '正在同步' : `${history.length} 个会话`}</Text>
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

          {historyLoading ? (
            <Flex className="chat-history-loading" align="center" justify="center"><Spin /></Flex>
          ) : filteredHistory.length === 0 ? (
            <Empty
              image={Empty.PRESENTED_IMAGE_SIMPLE}
              description={historyQuery ? '没有匹配的对话' : '开始第一次对话吧'}
            />
          ) : (
            <div className="history-panel-list">
              {filteredHistory.map((session) => (
                <button
                  type="button"
                  key={session.sessionId}
                  className={`history-panel-row${session.sessionId === sessionId && messages.length > 0 ? ' is-active' : ''}`}
                  disabled={openingSessionId !== null}
                  onClick={() => void openConversation(session)}
                >
                  <span className="history-panel-row-main">
                    <span className="history-panel-row-title">
                      {openingSessionId === session.sessionId && <Spin size="small" />}
                      {session.title}
                    </span>
                    <span className="history-panel-row-preview">{session.lastMessage}</span>
                  </span>
                  <span className="history-panel-row-time">{formatTime(session.updatedAt)}</span>
                </button>
              ))}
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
              <Text>Java 后端学习助手</Text>
            </div>
            <span className="assistant-online"><span /> 在线</span>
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
              <div className="chat-canvas">
            {showWelcome ? (
              <section className="chat-welcome" aria-labelledby="chat-title">
                <div className="assistant-symbol" aria-hidden="true">
                  <RobotOutlined />
                  <span className="assistant-status" />
                </div>
                <Text className="welcome-kicker">Java 后端学习助手</Text>
                <Title id="chat-title" level={1}>今天想解决什么问题？</Title>
                <Paragraph className="welcome-copy">
                  从代码、报错或一个还没理清的概念开始。
                </Paragraph>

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

              </section>
            ) : (
              <section className="conversation" aria-label="对话内容" aria-live="polite">
                {messages.filter((message) => message.content).map((message) => (
                  <div className={`message-row message-${message.role}`} key={message.id}>
                    {message.role === 'assistant' && (
                      <span className="message-avatar" aria-hidden="true"><RobotOutlined /></span>
                    )}
                    <div className="message-content">
                      {message.role === 'assistant' ? (
                        <div className="markdown-content">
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
                    </div>
                  </div>
                ))}
                {responding && (
                  <div className="message-row message-assistant">
                    <span className="message-avatar" aria-hidden="true"><RobotOutlined /></span>
                    <div className="typing-indicator" aria-label="正在回复">
                      <span /><span /><span />
                    </div>
                  </div>
                )}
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
                    <Tooltip title="停止生成">
                      <Button
                        type="primary"
                        icon={<StopOutlined />}
                        aria-label="停止生成"
                        onClick={() => activeRequest.current?.abort()}
                      />
                    </Tooltip>
                  ) : (
                    <Tooltip title="发送消息">
                      <Button
                        type="primary"
                        htmlType="submit"
                        icon={<SendOutlined />}
                        aria-label="发送消息"
                        disabled={!draft.trim()}
                      />
                    </Tooltip>
                  )}
                </Flex>
              </form>
            </ElectricBorder>
            <Text type="secondary" className="composer-note">回答仅供学习参考，请核对关键代码与配置。</Text>
              </div>
            </div>
          </GlowCursor>
        </section>
      </div>
    </main>
  )
}
