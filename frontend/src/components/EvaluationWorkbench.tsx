import {
  useCallback,
  useDeferredValue,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
  type UIEvent,
} from 'react'
import ReactMarkdown from 'react-markdown'
import remarkGfm from 'remark-gfm'
import {
  App as AntdApp,
  Alert,
  Button,
  Drawer,
  Empty,
  Input,
  Segmented,
  Spin,
  Tag,
  Tooltip,
  Typography,
} from 'antd'
import {
  ApiOutlined,
  CheckCircleOutlined,
  ClockCircleOutlined,
  CopyOutlined,
  DatabaseOutlined,
  ExperimentOutlined,
  MenuOutlined,
  ReloadOutlined,
  RobotOutlined,
  SearchOutlined,
  StopOutlined,
  ToolOutlined,
  WarningOutlined,
} from '@ant-design/icons'
import {
  getEvaluationRun,
  getEvaluationRuns,
  type EvaluationRunDetails,
  type EvaluationRunSummary,
  type EvaluationStatus,
  type EvaluationTraceEvent,
} from '../api/evaluations'
import { useAgentWorkspace } from '../contexts/AgentWorkspaceContext'

const { Paragraph, Text, Title } = Typography
type StatusFilter = 'ALL' | EvaluationStatus

function formatDate(value: string): string {
  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  }).format(new Date(value))
}

function formatDuration(value: number): string {
  if (value < 1000) return `${value} ms`
  return `${(value / 1000).toFixed(value < 10_000 ? 2 : 1)} s`
}

function prettyJson(value: string): string {
  try {
    return JSON.stringify(JSON.parse(value), null, 2)
  } catch {
    return value
  }
}

function compactTraceEvents(events: EvaluationTraceEvent[]): EvaluationTraceEvent[] {
  const chunks = events.filter((event) => event.eventType === 'MODEL_RESPONSE_CHUNK')
  if (chunks.length <= 1) return events

  const firstChunk = chunks[0]
  const lastChunk = chunks[chunks.length - 1]
  const summary: EvaluationTraceEvent = {
    ...firstChunk,
    eventType: 'MODEL_RESPONSE_CHUNKS',
    title: `模型流式响应（${chunks.length} 个分块）`,
    payloadJson: JSON.stringify({
      compacted: true,
      chunkCount: chunks.length,
      firstSequence: firstChunk.sequence,
      lastSequence: lastChunk.sequence,
      message: '分块事件已折叠，完整回答请查看模型回答。',
    }),
  }
  let inserted = false
  return events.flatMap((event) => {
    if (event.eventType !== 'MODEL_RESPONSE_CHUNK') return [event]
    if (inserted) return []
    inserted = true
    return [summary]
  })
}

function eventTone(eventType: string): string {
  if (eventType === 'TURN_CANCELLED') return 'cancelled'
  if (eventType.includes('FAILED') || eventType === 'ERROR') return 'error'
  if (eventType.startsWith('KNOWLEDGE')) return 'knowledge'
  if (eventType.startsWith('TOOL')) return 'tool'
  if (eventType.startsWith('MODEL') || eventType === 'TOKEN_USAGE') return 'model'
  if (eventType === 'TURN_COMPLETED') return 'success'
  return 'input'
}

function eventIcon(eventType: string): ReactNode {
  if (eventType === 'TURN_CANCELLED') return <StopOutlined />
  if (eventType.includes('FAILED') || eventType === 'ERROR') return <WarningOutlined />
  if (eventType.startsWith('KNOWLEDGE')) return <DatabaseOutlined />
  if (eventType.startsWith('TOOL')) return <ToolOutlined />
  if (eventType === 'MODEL_REQUEST') return <ApiOutlined />
  if (eventType.startsWith('MODEL') || eventType === 'TOKEN_USAGE') return <RobotOutlined />
  if (eventType === 'TURN_COMPLETED') return <CheckCircleOutlined />
  return <ClockCircleOutlined />
}

function stageLabel(stage: string): string {
  return ({
    input: '输入',
    knowledge: '知识库',
    model: '模型',
    tool: '工具',
    output: '输出',
    error: '错误',
  } as Record<string, string>)[stage] ?? stage
}

function statusLabel(status: EvaluationStatus): string {
  if (status === 'COMPLETED') return '已完成'
  if (status === 'CANCELLED') return '已终止'
  return '失败'
}

function statusColor(status: EvaluationStatus): string {
  if (status === 'COMPLETED') return 'green'
  if (status === 'CANCELLED') return 'default'
  return 'red'
}

export function EvaluationWorkbench() {
  const { message } = AntdApp.useApp()
  const { selectedAgent, error: agentError } = useAgentWorkspace()
  const selectedAgentId = selectedAgent?.id ?? null
  const [runs, setRuns] = useState<EvaluationRunSummary[]>([])
  const [selectedRunId, setSelectedRunId] = useState<number | null>(null)
  const [details, setDetails] = useState<EvaluationRunDetails | null>(null)
  const [selectedEventId, setSelectedEventId] = useState<number | null>(null)
  const [query, setQuery] = useState('')
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('ALL')
  const [loadingRuns, setLoadingRuns] = useState(true)
  const [loadingMoreRuns, setLoadingMoreRuns] = useState(false)
  const [runsPage, setRunsPage] = useState(0)
  const [runsHasMore, setRunsHasMore] = useState(true)
  const [loadingDetails, setLoadingDetails] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [runsDrawerOpen, setRunsDrawerOpen] = useState(false)
  const [rawDrawerOpen, setRawDrawerOpen] = useState(false)
  const runsRequestId = useRef(0)
  const detailRequestId = useRef(0)
  const runsAbortController = useRef<AbortController | null>(null)
  const detailRef = useRef<HTMLElement>(null)
  const deferredQuery = useDeferredValue(query.trim())

  const loadRuns = useCallback(async (page = 1, append = false) => {
    const requestId = ++runsRequestId.current
    runsAbortController.current?.abort()
    if (selectedAgentId === null) {
      runsAbortController.current = null
      setRuns([])
      setSelectedRunId(null)
      setDetails(null)
      setLoadingRuns(false)
      setLoadingMoreRuns(false)
      setRunsPage(0)
      setRunsHasMore(false)
      return
    }
    const controller = new AbortController()
    runsAbortController.current = controller
    append ? setLoadingMoreRuns(true) : setLoadingRuns(true)
    setError(null)
    try {
      const result = await getEvaluationRuns(
        selectedAgentId,
        page,
        20,
        deferredQuery || undefined,
        statusFilter === 'ALL' ? undefined : statusFilter,
        controller.signal,
      )
      if (requestId !== runsRequestId.current) return
      setRuns((current) => {
        if (!append) return result.items
        const existingIds = new Set(current.map((run) => run.id))
        return [...current, ...result.items.filter((run) => !existingIds.has(run.id))]
      })
      setRunsPage(result.page)
      setRunsHasMore(result.hasMore)
      if (!append) {
        setSelectedRunId((current) => (
          current !== null && result.items.some((run) => run.id === current)
            ? current
            : (result.items[0]?.id ?? null)
        ))
      }
    } catch (loadError) {
      if (loadError instanceof DOMException && loadError.name === 'AbortError') return
      if (requestId === runsRequestId.current) {
        setError(loadError instanceof Error ? loadError.message : '追踪记录加载失败')
      }
    } finally {
      if (runsAbortController.current === controller) runsAbortController.current = null
      if (requestId === runsRequestId.current) {
        setLoadingRuns(false)
        setLoadingMoreRuns(false)
      }
    }
  }, [deferredQuery, selectedAgentId, statusFilter])

  const loadMoreRuns = useCallback(() => {
    if (loadingRuns || loadingMoreRuns || !runsHasMore) return
    void loadRuns(runsPage + 1, true)
  }, [loadRuns, loadingMoreRuns, loadingRuns, runsHasMore, runsPage])

  useEffect(() => {
    runsAbortController.current?.abort()
    runsRequestId.current += 1
    detailRequestId.current += 1
    setRuns([])
    setRunsPage(0)
    setRunsHasMore(true)
    setLoadingMoreRuns(false)
    setSelectedRunId(null)
    setDetails(null)
    setSelectedEventId(null)
    setError(null)
    setRunsDrawerOpen(false)
    setRawDrawerOpen(false)
  }, [selectedAgentId])

  useEffect(() => () => runsAbortController.current?.abort(), [])

  useEffect(() => {
    void loadRuns()
  }, [loadRuns])

  useEffect(() => {
    const requestId = ++detailRequestId.current
    if (selectedAgentId === null || selectedRunId === null) {
      setDetails(null)
      setSelectedEventId(null)
      setLoadingDetails(false)
      return
    }
    const controller = new AbortController()
    setLoadingDetails(true)
    void getEvaluationRun(selectedAgentId, selectedRunId, controller.signal)
      .then((nextDetails) => {
        if (requestId !== detailRequestId.current) return
        setDetails(nextDetails)
        setSelectedEventId(nextDetails.events[0]?.id ?? null)
        setError(null)
      })
      .catch((loadError) => {
        if (loadError instanceof DOMException && loadError.name === 'AbortError') return
        if (requestId !== detailRequestId.current) return
        setDetails(null)
        setError(loadError instanceof Error ? loadError.message : '追踪详情加载失败')
      })
      .finally(() => {
        if (!controller.signal.aborted && requestId === detailRequestId.current) setLoadingDetails(false)
      })
    return () => controller.abort()
  }, [selectedAgentId, selectedRunId])

  useEffect(() => {
    detailRef.current?.scrollTo({ top: 0 })
  }, [details?.id])

  useEffect(() => {
    document.querySelectorAll<HTMLElement>('.evaluation-raw-content pre')
      .forEach((element) => element.scrollTo({ top: 0 }))
  }, [selectedEventId])

  const timelineEvents = useMemo(
    () => compactTraceEvents(details?.events ?? []),
    [details?.events],
  )
  const selectedEvent = timelineEvents.find((event) => event.id === selectedEventId)
    ?? timelineEvents[0]
    ?? null
  const selectedPayload = useMemo(
    () => selectedEvent === null ? '' : prettyJson(selectedEvent.payloadJson),
    [selectedEvent],
  )
  const completedCount = runs.filter((run) => run.status === 'COMPLETED').length
  const cancelledCount = runs.filter((run) => run.status === 'CANCELLED').length
  const failedCount = runs.filter((run) => run.status === 'FAILED').length
  const averageDuration = runs.length === 0
    ? 0
    : Math.round(runs.reduce((sum, run) => sum + run.durationMs, 0) / runs.length)

  const selectRun = (runId: number) => {
    setSelectedRunId(runId)
    setRunsDrawerOpen(false)
  }

  const handleRunListScroll = useCallback((event: UIEvent<HTMLDivElement>) => {
    const element = event.currentTarget
    if (element.scrollHeight - element.scrollTop - element.clientHeight <= 80) {
      loadMoreRuns()
    }
  }, [loadMoreRuns])

  const selectEvent = (event: EvaluationTraceEvent) => {
    setSelectedEventId(event.id)
    if (window.matchMedia('(max-width: 1180px)').matches) {
      setRawDrawerOpen(true)
    }
  }

  const copyRawData = async () => {
    if (selectedEvent === null) return
    try {
      await navigator.clipboard.writeText(selectedPayload)
      void message.success('原始数据已复制')
    } catch {
      void message.error('浏览器未允许复制，请手动选择文本')
    }
  }

  const runDirectory = (
    <div className="evaluation-run-directory-content">
      <div className="evaluation-run-directory-heading">
        <Text strong>追踪记录</Text>
        <Text type="secondary">{runs.length}</Text>
      </div>
      {loadingRuns && runs.length === 0 ? (
        <div className="evaluation-directory-loading"><Spin size="small" /><Text type="secondary">正在读取追踪记录</Text></div>
      ) : runs.length === 0 ? (
        <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={deferredQuery || statusFilter !== 'ALL' ? '没有匹配的运行' : '新对话完成后会出现在这里'} />
      ) : (
        <div className="evaluation-run-list" onScroll={handleRunListScroll}>
          {runs.map((run) => (
            <button
              className={`evaluation-run-item${run.id === selectedRunId ? ' is-selected' : ''}`}
              key={run.id}
              type="button"
              onClick={() => selectRun(run.id)}
            >
              <span className={`evaluation-run-status is-${run.status.toLowerCase()}`} />
              <span className="evaluation-run-copy">
                <span>{run.userMessage}</span>
                <span>{run.model} · {formatDate(run.startedAt)}</span>
                <span>{formatDuration(run.durationMs)} · {run.eventCount} 个事件</span>
              </span>
            </button>
          ))}
          {loadingMoreRuns && (
            <div className="evaluation-directory-loading-more">
              <Spin size="small" />
              <Text type="secondary">正在加载更多</Text>
            </div>
          )}
        </div>
      )}
    </div>
  )

  const rawInspector = (
    <div className="evaluation-raw-content">
      <header className="evaluation-raw-heading">
        <div>
          <Text strong>原始数据</Text>
          <Text type="secondary">{selectedEvent?.eventType ?? '未选择事件'}</Text>
        </div>
        <Tooltip title="复制 JSON">
          <Button
            type="text"
            icon={<CopyOutlined />}
            disabled={selectedEvent === null}
            aria-label="复制原始数据"
            onClick={() => void copyRawData()}
          />
        </Tooltip>
      </header>
      {selectedEvent === null ? (
        <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="选择一个事件查看原始数据" />
      ) : (
        <>
          <div className="evaluation-raw-meta">
            <Text>{selectedEvent.title}</Text>
            <Text type="secondary">序号 {selectedEvent.sequence} · +{formatDuration(selectedEvent.offsetMs)}</Text>
          </div>
          <pre>{selectedPayload}</pre>
        </>
      )}
    </div>
  )

  return (
    <main className="evaluation-workbench-page">
      <header className="evaluation-page-header">
        <div>
          <Text type="secondary">{selectedAgent?.name ?? '未选择 Agent'}</Text>
          <Title level={2}>运行追踪</Title>
        </div>
        <Button
          icon={<ReloadOutlined spin={loadingRuns} />}
          disabled={loadingRuns || selectedAgentId === null}
          onClick={() => void loadRuns()}
        >
          刷新记录
        </Button>
      </header>

      <section className="evaluation-page-content">
        <div className="evaluation-summary-band">
          <span className="evaluation-summary-icon"><ExperimentOutlined /></span>
          <div>
            <Text strong>{runs.length} 次模型运行</Text>
            <Text type="secondary">{selectedAgent?.name ?? '请先在智能对话中选择 Agent'}</Text>
          </div>
          <div className="evaluation-summary-metrics">
            <span><strong>{completedCount}</strong><small>完成</small></span>
            <span><strong>{failedCount}</strong><small>失败</small></span>
            <span><strong>{cancelledCount}</strong><small>终止</small></span>
            <span><strong>{formatDuration(averageDuration)}</strong><small>平均耗时</small></span>
          </div>
        </div>

        {(error || agentError) && (
          <Alert
            className="evaluation-alert"
            type="error"
            showIcon
            title={error ?? agentError}
            action={error
              ? <Button size="small" danger onClick={() => void loadRuns()}>重新加载</Button>
              : undefined}
          />
        )}

        <div className="evaluation-toolbar">
          <Input
            allowClear
            value={query}
            prefix={<SearchOutlined />}
            placeholder="搜索问题、会话、任务或模型"
            aria-label="搜索追踪记录"
            onChange={(event) => setQuery(event.target.value)}
          />
          <Segmented<StatusFilter>
            value={statusFilter}
            options={[
              { value: 'ALL', label: '全部' },
              { value: 'COMPLETED', label: '已完成' },
              { value: 'FAILED', label: '失败' },
              { value: 'CANCELLED', label: '已终止' },
            ]}
            onChange={setStatusFilter}
          />
          <Button className="evaluation-mobile-runs" icon={<MenuOutlined />} onClick={() => setRunsDrawerOpen(true)}>
            选择运行
          </Button>
        </div>

        <div className="evaluation-workbench">
          <aside className="evaluation-run-directory" aria-label="追踪记录列表">{runDirectory}</aside>

          <section ref={detailRef} className="evaluation-run-detail" aria-live="polite">
            {loadingDetails ? (
              <div className="evaluation-detail-loading"><Spin /><Text type="secondary">正在读取完整追踪</Text></div>
            ) : details === null ? (
              <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="选择一次运行查看完整流程" />
            ) : (
              <>
                <header className="evaluation-detail-header">
                  <div>
                    <div className="evaluation-detail-status">
                      <Tag color={statusColor(details.status)}>{statusLabel(details.status)}</Tag>
                      <Text code>{details.provider}</Text>
                    </div>
                    <Title level={3}>{details.model}</Title>
                    <Text type="secondary">{details.taskId}</Text>
                  </div>
                  <div className="evaluation-detail-metrics">
                    <span><strong>{formatDuration(details.durationMs)}</strong><small>总耗时</small></span>
                    <span><strong>{details.totalTokens ?? '-'}</strong><small>Token</small></span>
                    <span><strong>{details.eventCount}</strong><small>事件</small></span>
                  </div>
                </header>

                <div className="evaluation-conversation-copy">
                  <div>
                    <Text type="secondary">用户输入</Text>
                    <Paragraph>{details.userMessage}</Paragraph>
                  </div>
                  <div>
                    <Text type="secondary">模型回答</Text>
                    {details.responseText ? (
                      <div className="evaluation-response-markdown">
                        <ReactMarkdown
                          remarkPlugins={[remarkGfm]}
                          components={{
                            a: ({ node: _node, ...props }) => (
                              <a {...props} target="_blank" rel="noreferrer" />
                            ),
                          }}
                        >
                          {details.responseText}
                        </ReactMarkdown>
                      </div>
                    ) : (
                      <Paragraph type="secondary">{details.errorMessage || '未产生回答'}</Paragraph>
                    )}
                  </div>
                </div>

                <div className="evaluation-timeline-heading">
                  <Text strong>执行时间线</Text>
                  <Text type="secondary">
                    {timelineEvents.length === details.events.length
                      ? `${timelineEvents.length} 个事件`
                      : `显示 ${timelineEvents.length} / ${details.events.length} 个事件`}
                  </Text>
                </div>
                <div className="evaluation-timeline">
                  {timelineEvents.map((event) => (
                    <button
                      className={`evaluation-event is-${eventTone(event.eventType)}${event.id === selectedEvent?.id ? ' is-selected' : ''}`}
                      key={event.id}
                      type="button"
                      onClick={() => selectEvent(event)}
                    >
                      <span className="evaluation-event-icon">{eventIcon(event.eventType)}</span>
                      <span className="evaluation-event-main">
                        <span>
                          <strong>{event.title}</strong>
                          <Tag>{stageLabel(event.stage)}</Tag>
                        </span>
                        <code>{event.eventType}</code>
                      </span>
                      <span className="evaluation-event-time">
                        <strong>+{formatDuration(event.offsetMs)}</strong>
                        {event.durationMs !== null && <small>耗时 {formatDuration(event.durationMs)}</small>}
                      </span>
                    </button>
                  ))}
                </div>
              </>
            )}
          </section>

          <aside className="evaluation-raw-inspector" aria-label="事件原始数据">{rawInspector}</aside>
        </div>
      </section>

      <Drawer
        className="evaluation-runs-drawer"
        title="追踪记录"
        placement="left"
        size="min(380px, 92vw)"
        open={runsDrawerOpen}
        onClose={() => setRunsDrawerOpen(false)}
      >
        {runDirectory}
      </Drawer>
      <Drawer
        className="evaluation-raw-drawer"
        title="事件原始数据"
        placement="right"
        size="min(620px, 96vw)"
        open={rawDrawerOpen}
        onClose={() => setRawDrawerOpen(false)}
      >
        {rawInspector}
      </Drawer>
    </main>
  )
}
