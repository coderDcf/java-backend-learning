export interface KnowledgeBaseSummary {
  id: number
  slug: string
  name: string
  description: string | null
  documentCount: number
  readyDocumentCount: number
  processingDocumentCount: number
  createdAt: string
  updatedAt: string
}

export type KnowledgeDocumentStatus = 'QUEUED' | 'PROCESSING' | 'READY' | 'FAILED'

export interface KnowledgeDocumentSummary {
  id: number
  knowledgeBaseId: number
  fileName: string
  contentType: string | null
  sizeBytes: number
  status: KnowledgeDocumentStatus
  chunkCount: number
  progress: number
  errorMessage: string | null
  indexedAt: string | null
  createdAt: string
  updatedAt: string
}

export interface KnowledgeSearchResult {
  chunkId: number
  documentId: number
  fileName: string
  pageNumber: number | null
  sectionTitle: string | null
  excerpt: string
  score: number
}

interface ApiResponse<T> {
  success: boolean
  message: string
  data: T
}

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch(url, init)
  } catch {
    throw new Error('无法连接后端服务，请确认 Spring Boot 已启动')
  }

  const body = await response.json().catch(() => null) as ApiResponse<T> | null
  if (!response.ok || !body?.success) {
    throw new Error(body?.message ?? `请求失败（HTTP ${response.status}）`)
  }
  return body.data
}

export function getKnowledgeBases(): Promise<KnowledgeBaseSummary[]> {
  return request<KnowledgeBaseSummary[]>('/api/knowledge-bases')
}

export function createKnowledgeBase(name: string, description: string): Promise<KnowledgeBaseSummary> {
  return request<KnowledgeBaseSummary>('/api/knowledge-bases', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name, description }),
  })
}

export function getKnowledgeDocuments(knowledgeBaseId: number): Promise<KnowledgeDocumentSummary[]> {
  return request<KnowledgeDocumentSummary[]>(`/api/knowledge-bases/${knowledgeBaseId}/documents`)
}

export function getKnowledgeDocumentContentUrl(
  knowledgeBaseId: number,
  documentId: number,
): string {
  return `/api/knowledge-bases/${knowledgeBaseId}/documents/${documentId}/content`
}

export function getKnowledgeDocumentPreviewTextUrl(
  knowledgeBaseId: number,
  documentId: number,
): string {
  return `/api/knowledge-bases/${knowledgeBaseId}/documents/${documentId}/preview-text`
}

export function uploadKnowledgeDocument(
  knowledgeBaseId: number,
  file: File,
): Promise<KnowledgeDocumentSummary> {
  const formData = new FormData()
  formData.append('file', file)
  return request<KnowledgeDocumentSummary>(`/api/knowledge-bases/${knowledgeBaseId}/documents`, {
    method: 'POST',
    body: formData,
  })
}

export function reindexKnowledgeDocument(
  knowledgeBaseId: number,
  documentId: number,
): Promise<KnowledgeDocumentSummary> {
  return request<KnowledgeDocumentSummary>(
    `/api/knowledge-bases/${knowledgeBaseId}/documents/${documentId}/reindex`,
    { method: 'POST' },
  )
}

export function deleteKnowledgeDocument(
  knowledgeBaseId: number,
  documentId: number,
): Promise<void> {
  return request<void>(`/api/knowledge-bases/${knowledgeBaseId}/documents/${documentId}`, {
    method: 'DELETE',
  })
}

export function searchKnowledgeBase(
  knowledgeBaseId: number,
  query: string,
  topK = 8,
  similarityThreshold = 0.5,
): Promise<KnowledgeSearchResult[]> {
  return request<KnowledgeSearchResult[]>(`/api/knowledge-bases/${knowledgeBaseId}/search`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ query, topK, similarityThreshold }),
  })
}
