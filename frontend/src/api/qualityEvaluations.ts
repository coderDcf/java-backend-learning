import { apiUrl } from './url'
import { apiFetch } from './request'

export type EvaluationRuleType =
  | 'EXPECTED_ANSWER'
  | 'REFERENCE_FACTS'
  | 'CONTAINS_ALL'
  | 'CONTAINS_ANY'
  | 'NOT_CONTAINS'
  | 'REGEX'
  | 'MAX_DURATION_MS'
  | 'MAX_TOTAL_TOKENS'
  | 'REQUIRED_TOOL'
  | 'FORBIDDEN_TOOL'
  | 'MIN_CITATIONS'
  | 'JSON_VALID'

export interface RuleConfiguration {
  values: string[]
  pattern: string | null
  threshold: number | null
  caseSensitive: boolean
}

export interface EvaluationCaseInput {
  name: string
  userInput: string
  expectedAnswer: string | null
  referenceFacts: string[]
  priority: 'LOW' | 'NORMAL' | 'HIGH' | 'CRITICAL'
}

export interface EvaluationMetricInput {
  name: string
  type: EvaluationRuleType
  configuration: RuleConfiguration
  weight: number
  required: boolean
}

export interface DatasetInput {
  name: string
  description: string | null
  passingScore: number
  cases: EvaluationCaseInput[]
  metrics: EvaluationMetricInput[]
}

export interface DatasetSummary {
  id: number
  name: string
  description: string | null
  latestVersionId: number
  latestVersion: number
  passingScore: number
  caseCount: number
  metricCount: number
  createdAt: string
  updatedAt: string
}

export interface EvaluationCaseDetails extends EvaluationCaseInput {
  id: number
  sortOrder: number
}

export interface EvaluationMetricDetails extends EvaluationMetricInput {
  id: number
  sortOrder: number
}

export interface DatasetDetails {
  id: number
  name: string
  description: string | null
  version: {
    id: number
    version: number
    passingScore: number
    cases: EvaluationCaseDetails[]
    metrics: EvaluationMetricDetails[]
    createdAt: string
  }
  createdAt: string
  updatedAt: string
}

export type ExperimentStatus = 'QUEUED' | 'PROCESSING' | 'COMPLETED' | 'FAILED'

export interface ExperimentSummary {
  id: number
  datasetVersionId: number
  datasetId: number
  datasetName: string
  datasetVersion: number
  agentId: number
  agentName: string
  name: string
  status: ExperimentStatus
  totalCases: number
  completedCases: number
  passedCases: number
  averageScore: number | null
  errorMessage: string | null
  createdAt: string
  startedAt: string | null
  completedAt: string | null
}

export interface RuleScoreDetails {
  id: number
  metricId: number
  metricName: string
  metricType: EvaluationRuleType
  score: number
  passed: boolean
  reason: string
}

export interface CaseRunDetails {
  id: number
  caseId: number
  caseName: string
  userInput: string
  expectedAnswer: string | null
  priority: EvaluationCaseInput['priority']
  status: 'QUEUED' | 'RUNNING' | 'COMPLETED' | 'FAILED'
  responseText: string | null
  errorMessage: string | null
  durationMs: number | null
  totalTokens: number | null
  citationCount: number
  toolNames: string[]
  score: number | null
  passed: boolean | null
  traceRunId: number | null
  startedAt: string | null
  completedAt: string | null
  scores: RuleScoreDetails[]
}

export interface ExperimentDetails {
  summary: ExperimentSummary
  caseRuns: CaseRunDetails[]
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await apiFetch(url, {
      ...init,
      headers: {
        'Content-Type': 'application/json',
        ...init?.headers,
      },
    })
  } catch {
    throw new Error('无法连接后端服务，请确认 Spring Boot 已启动')
  }
  const body = await response.json().catch(() => null) as ApiResponse<T> | null
  if (!response.ok || !body?.success) {
    throw new Error(body?.message ?? `请求失败（HTTP ${response.status}）`)
  }
  return body.data
}

export function getDatasets(): Promise<DatasetSummary[]> {
  return request<DatasetSummary[]>('/api/quality-evaluations/datasets')
}

export function getDataset(datasetId: number): Promise<DatasetDetails> {
  return request<DatasetDetails>(apiUrl('/api/quality-evaluations/datasets', { datasetId }))
}

export function createDataset(input: DatasetInput): Promise<DatasetDetails> {
  return request<DatasetDetails>('/api/quality-evaluations/datasets', {
    method: 'POST',
    body: JSON.stringify(input),
  })
}

export function createDatasetVersion(datasetId: number, input: DatasetInput): Promise<DatasetDetails> {
  return request<DatasetDetails>(apiUrl('/api/quality-evaluations/datasets', { datasetId }), {
    method: 'PUT',
    body: JSON.stringify(input),
  })
}

export function getExperiments(agentId: number): Promise<ExperimentSummary[]> {
  return request<ExperimentSummary[]>(apiUrl('/api/quality-evaluations/experiments', { agentId }))
}

export function getExperiment(agentId: number, experimentId: number): Promise<ExperimentDetails> {
  return request<ExperimentDetails>(apiUrl('/api/quality-evaluations/experiments', {
    agentId,
    experimentId,
  }))
}

export function createExperiment(
  datasetVersionId: number,
  agentId: number,
  name: string,
): Promise<ExperimentSummary> {
  return request<ExperimentSummary>('/api/quality-evaluations/experiments', {
    method: 'POST',
    body: JSON.stringify({ datasetVersionId, agentId, name }),
  })
}
