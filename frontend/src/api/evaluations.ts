export type EvaluationStatus = 'COMPLETED' | 'FAILED'

export interface EvaluationRunSummary {
  id: number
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

export function getEvaluationRuns(): Promise<EvaluationRunSummary[]> {
  return request<EvaluationRunSummary[]>('/api/evaluations/runs')
}

export function getEvaluationRun(runId: number): Promise<EvaluationRunDetails> {
  return request<EvaluationRunDetails>(`/api/evaluations/runs/${runId}`)
}
