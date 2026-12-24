import { apiUrl } from './url'
import { apiFetch } from './request'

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
  tokenCount: number | null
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
    response = await apiFetch(url, init)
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
  return request<KnowledgeDocumentSummary[]>(apiUrl('/api/knowledge-bases/documents', { knowledgeBaseId }))
}

export function getKnowledgeDocumentContentUrl(
  knowledgeBaseId: number,
  documentId: number,
): string {
  return apiUrl('/api/knowledge-bases/documents/content', { knowledgeBaseId, documentId })
}

export function getKnowledgeDocumentPreviewTextUrl(
  knowledgeBaseId: number,
  documentId: number,
): string {
  return apiUrl('/api/knowledge-bases/documents/preview-text', { knowledgeBaseId, documentId })
}

export function uploadKnowledgeDocument(
  knowledgeBaseId: number,
  file: File,
): Promise<KnowledgeDocumentSummary> {
  const formData = new FormData()
  formData.append('file', file)
  return request<KnowledgeDocumentSummary>(apiUrl('/api/knowledge-bases/documents', { knowledgeBaseId }), {
    method: 'POST',
    body: formData,
  })
}

export function reindexKnowledgeDocument(
  knowledgeBaseId: number,
  documentId: number,
): Promise<KnowledgeDocumentSummary> {
  return request<KnowledgeDocumentSummary>(
    apiUrl('/api/knowledge-bases/documents/reindex', { knowledgeBaseId, documentId }),
    { method: 'POST' },
  )
}

export function deleteKnowledgeDocument(
  knowledgeBaseId: number,
  documentId: number,
): Promise<void> {
  return request<void>(apiUrl('/api/knowledge-bases/documents', { knowledgeBaseId, documentId }), {
    method: 'DELETE',
  })
}

export function searchKnowledgeBase(
  knowledgeBaseId: number,
  query: string,
  topK = 8,
  similarityThreshold = 0.5,
): Promise<KnowledgeSearchResult[]> {
  return request<KnowledgeSearchResult[]>(apiUrl('/api/knowledge-bases/search', { knowledgeBaseId }), {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ query, topK, similarityThreshold }),
  })
}
