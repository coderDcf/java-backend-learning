import type { ApiResponse, Task, TaskPayload, TaskStatus } from '../types/task'

const TASKS_ENDPOINT = '/api/tasks'

export class ApiError extends Error {
  constructor(
    message: string,
    public readonly status: number,
  ) {
    super(message)
    this.name = 'ApiError'
  }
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
    throw new ApiError('无法连接后端服务，请确认 Spring Boot 已在 8080 端口启动', 0)
  }

  const body = (await response.json().catch(() => null)) as ApiResponse<T> | null

  if (!response.ok || !body?.success) {
    throw new ApiError(body?.message ?? '请求失败，请稍后重试', response.status)
  }

  return body.data
}

export function getTasks(): Promise<Task[]> {
  return request<Task[]>(TASKS_ENDPOINT)
}

export function createTask(payload: TaskPayload): Promise<Task> {
  return request<Task>(TASKS_ENDPOINT, {
    method: 'POST',
    body: JSON.stringify(payload),
  })
}

export function updateTask(id: number, payload: TaskPayload): Promise<void> {
  return request<void>(`${TASKS_ENDPOINT}/update`, {
    method: 'POST',
    body: JSON.stringify({ id, ...payload }),
  })
}

export function updateTaskStatus(id: number, status: TaskStatus): Promise<Task> {
  return request<Task>(`${TASKS_ENDPOINT}/status`, {
    method: 'POST',
    body: JSON.stringify({ id, status }),
  })
}

export function deleteTask(id: number): Promise<void> {
  return request<void>(`${TASKS_ENDPOINT}?id=${encodeURIComponent(id)}`, {
    method: 'DELETE',
  })
}
