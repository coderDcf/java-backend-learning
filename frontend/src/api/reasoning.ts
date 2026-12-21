import type { ToolExecutionDetails } from './toolExecution'
import type { KnowledgeSearchResult } from './knowledge'

export interface KnowledgeTraceDetails {
  id: string
  query: string
  status: 'RUNNING' | 'SUCCESS' | 'FAILED'
  resultCount: number
  durationMs: number | null
  errorMessage: string | null
}

export interface ThinkingStepDetails {
  id: string
  type: 'REASONING' | 'KNOWLEDGE' | 'TOOL'
  status: string
  title: string
  content: string | null
  tool: ToolExecutionDetails | null
  knowledge: KnowledgeTraceDetails | null
  citations: KnowledgeSearchResult[]
}

export interface ReasoningTraceDetails {
  summary: string
  content: string | null
  model: string
  durationMs: number
  citationCount: number
  toolCount: number
  steps: ThinkingStepDetails[]
}
