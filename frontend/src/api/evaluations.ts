import { apiUrl } from './url'
import { apiFetch } from './request'

export type EvaluationStatus = 'COMPLETED' | 'FAILED' | 'CANCELLED'

export interface EvaluationRunSummary {
  id: number
  agentId: number
  sessionId: string
  taskId: string
  status: EvaluationStatus
  provider: string
  model: string
  userMessage: string
  responsePreview: string
  promptTokens: number | null
  completionTokens: number | null
  totalTokens: number | null
  durationMs: number
  eventCount: number
  startedAt: string
  completedAt: string
}

export interface EvaluationTraceEvent {
  id: number
  sequence: number
  eventType: string
  stage: string
  title: string
  payloadJson: string
  durationMs: number | null
  offsetMs: number
  createdAt: string
}

export interface EvaluationRunDetails extends Omit<EvaluationRunSummary, 'responsePreview'> {
  responseText: string | null
  errorMessage: string | null
  events: EvaluationTraceEvent[]
}

export interface EvaluationRunPage {
  items: EvaluationRunSummary[]
  page: number
  pageSize: number
  hasMore: boolean
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

async function request<T>(url: string, signal?: AbortSignal): Promise<T> {
  let response: Response
  try {
    response = await apiFetch(url, { signal })
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error
    throw new Error('无法连接后端服务，请确认 Spring Boot 已启动')
  }

  const body = await response.json().catch(() => null) as ApiResponse<T> | null
  if (!response.ok || !body?.success) {
    throw new Error(body?.message ?? `请求失败（HTTP ${response.status}）`)
  }
  return body.data
}

export function getEvaluationRuns(
  agentId: number,
  page = 1,
  pageSize = 20,
  query?: string,
  status?: EvaluationStatus,
  signal?: AbortSignal,
): Promise<EvaluationRunPage> {
  return request<EvaluationRunPage>(apiUrl('/api/evaluations/runs', {
    agentId,
    page,
    pageSize,
    query,
    status,
  }), signal)
}

export function getEvaluationRun(
  agentId: number,
  runId: number,
  signal?: AbortSignal,
): Promise<EvaluationRunDetails> {
  return request<EvaluationRunDetails>(apiUrl('/api/evaluations/runs', { agentId, runId }), signal)
}
