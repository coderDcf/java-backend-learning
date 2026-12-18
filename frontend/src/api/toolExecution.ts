export type ToolExecutionStatus = 'RUNNING' | 'SUCCESS' | 'FAILED'

export interface ToolExecutionDetails {
  id: string
  name: string
  sourceType: 'LOCAL' | 'MCP' | string
  status: ToolExecutionStatus
  request: string | null
  response: string | null
  durationMs: number | null
  startedAt: string
}
