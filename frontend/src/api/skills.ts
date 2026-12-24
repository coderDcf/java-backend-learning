import { apiUrl } from './url'
import { apiFetch } from './request'

export interface SkillDetails {
  id: number
  key: string
  name: string
  description: string
  instructions: string
  priority: number
  intentExamples: string[]
  requiredToolNames: string[]
  requiredMcpServerKeys: string[]
  active: boolean
  agentCount: number
  invocationCount: number
  lastInvokedAt: string | null
  createdAt: string
  updatedAt: string
}

export interface SkillInvocationDetails {
  id: number
  skillId: number
  skillKey: string
  skillName: string
  agentId: number
  agentName: string
  sessionId: string
  taskId: string
  modelName: string
  activationSource: 'MODEL_TOOL_CALL' | 'LEGACY_BOUND'
  activationReason: string | null
  status: 'RUNNING' | 'SUCCESS' | 'FAILED' | 'CANCELLED'
  durationMs: number | null
  errorMessage: string | null
  startedAt: string
  completedAt: string | null
}

export interface SkillInput {
  key: string
  name: string
  description: string
  instructions: string
  priority: number
  intentExamples: string[]
  requiredToolNames: string[]
  requiredMcpServerKeys: string[]
  active: boolean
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

export function getSkills(): Promise<SkillDetails[]> {
  return request<SkillDetails[]>('/api/skills')
}

export function createSkill(input: SkillInput): Promise<SkillDetails> {
  return request<SkillDetails>('/api/skills', {
    method: 'POST',
    body: JSON.stringify(input),
  })
}

export function updateSkill(skillId: number, input: SkillInput): Promise<SkillDetails> {
  return request<SkillDetails>(apiUrl('/api/skills', { skillId }), {
    method: 'PUT',
    body: JSON.stringify(input),
  })
}

export function updateSkillStatus(skillId: number, active: boolean): Promise<SkillDetails> {
  return request<SkillDetails>(apiUrl('/api/skills/status', { skillId }), {
    method: 'PATCH',
    body: JSON.stringify({ active }),
  })
}

export async function deleteSkill(skillId: number): Promise<void> {
  await request<void>(apiUrl('/api/skills', { skillId }), { method: 'DELETE' })
}

export function getSkillInvocations(skillId: number): Promise<SkillInvocationDetails[]> {
  return request<SkillInvocationDetails[]>(apiUrl('/api/skills/invocations', { skillId }))
}
