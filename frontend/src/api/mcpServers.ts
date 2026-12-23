import { apiUrl } from './url'

export interface McpServerDetails {
  id: number
  key: string
  name: string
  endpoint: string
  transport: 'STREAMABLE_HTTP'
  authType: 'NONE' | 'BEARER'
  credentialRef: string | null
  enabled: boolean
  configured: boolean
  agentCount: number
  createdAt: string
  updatedAt: string
}

export interface McpServerInput {
  key: string
  name: string
  endpoint: string
  transport: 'STREAMABLE_HTTP'
  authType: 'NONE' | 'BEARER'
  credentialRef?: string | null
  enabled: boolean
}

export interface McpToolDefinition {
  name: string
  description: string
  sourceType: string
  inputSchema: string
}

export interface McpConnectionTestResult {
  serverId: number
  serverName: string
  implementationName: string | null
  implementationVersion: string | null
  protocolVersion: string
  tools: McpToolDefinition[]
}

export interface McpToolCallResult {
  serverId: number
  serverName: string
  toolName: string
  error: boolean
  content: unknown
  structuredContent: unknown | null
  durationMs: number
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch(url, {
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

export function getMcpServers(): Promise<McpServerDetails[]> {
  return request<McpServerDetails[]>('/api/mcp-servers')
}

export function createMcpServer(input: McpServerInput): Promise<McpServerDetails> {
  return request<McpServerDetails>('/api/mcp-servers', {
    method: 'POST',
    body: JSON.stringify(input),
  })
}

export function updateMcpServer(serverId: number, input: McpServerInput): Promise<McpServerDetails> {
  return request<McpServerDetails>(apiUrl('/api/mcp-servers', { serverId }), {
    method: 'PUT',
    body: JSON.stringify(input),
  })
}

export function updateMcpServerStatus(serverId: number, enabled: boolean): Promise<McpServerDetails> {
  return request<McpServerDetails>(apiUrl('/api/mcp-servers/status', { serverId }), {
    method: 'PATCH',
    body: JSON.stringify({ enabled }),
  })
}

export function testMcpServer(serverId: number): Promise<McpConnectionTestResult> {
  return request<McpConnectionTestResult>(apiUrl('/api/mcp-servers/test', { serverId }), {
    method: 'POST',
  })
}

export function callMcpTool(
  serverId: number,
  toolName: string,
  argumentsValue: Record<string, unknown>,
): Promise<McpToolCallResult> {
  return request<McpToolCallResult>(apiUrl('/api/mcp-servers/tools/call', { serverId }), {
    method: 'POST',
    body: JSON.stringify({ toolName, arguments: argumentsValue }),
  })
}

export async function deleteMcpServer(serverId: number): Promise<void> {
  await request<void>(apiUrl('/api/mcp-servers', { serverId }), { method: 'DELETE' })
}
