export type TaskStatus = 'TODO' | 'IN_PROGRESS' | 'DONE' | 'CANCELLED'
export type TaskPriority = 'LOW' | 'MEDIUM' | 'HIGH'

export interface Task {
  id: number
  title: string
  description: string
  status: TaskStatus
  priority: TaskPriority
  createdAt: string
  completedAt: string | null
}

export interface TaskPayload {
  title: string
  description: string
}

export interface ApiResponse<T> {
  code: number
  success: boolean
  message: string
  data: T
}
