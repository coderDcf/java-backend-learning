import { useEffect, useRef, useState } from 'react'
import { Typography } from 'antd'
import {
  BulbOutlined,
  CheckCircleOutlined,
  CloseCircleOutlined,
  DatabaseOutlined,
  LoadingOutlined,
  RightOutlined,
  ToolOutlined,
} from '@ant-design/icons'
import type { ToolExecutionDetails, ToolExecutionStatus } from '../../api/toolExecution'
import type { ReasoningTraceDetails, ThinkingStepDetails } from '../../api/reasoning'
import { getToolDisplayName } from '../../utils/toolLabels'

const { Paragraph, Text } = Typography

type PanelToggleHandler = (element: HTMLDetailsElement, open: boolean) => void

function formatDuration(value: number): string {
  return value < 1000 ? `${value} ms` : `${(value / 1000).toFixed(1)} s`
}

export function ThinkingProcessPanel({
  steps,
  streaming,
  onToggle,
}: {
  steps: ThinkingStepDetails[]
  streaming: boolean
  onToggle: PanelToggleHandler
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
  onToggle: PanelToggleHandler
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
        <Text type="secondary">{formatDuration(knowledge.durationMs)}</Text>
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

export function ReasoningPanel({
  reasoning,
  onToggle,
}: {
  reasoning: ReasoningTraceDetails
  onToggle: PanelToggleHandler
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
          <div><dt>响应耗时</dt><dd>{formatDuration(reasoning.durationMs)}</dd></div>
          <div><dt>知识片段</dt><dd>{reasoning.citationCount}</dd></div>
          <div><dt>工具调用</dt><dd>{reasoning.toolCount}</dd></div>
        </dl>
      </div>
    </details>
  )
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

function ToolExecutionPanel({
  tool,
  onToggle,
}: {
  tool: ToolExecutionDetails
  onToggle: PanelToggleHandler
}) {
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
