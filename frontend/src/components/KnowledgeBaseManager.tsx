import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import {
  App as AntdApp,
  Alert,
  Button,
  Drawer,
  Empty,
  Form,
  Input,
  Modal,
  Popconfirm,
  Progress,
  Segmented,
  Select,
  Space,
  Spin,
  Table,
  Tag,
  Tooltip,
  Typography,
  type TableColumnsType,
} from 'antd'
import ReactMarkdown from 'react-markdown'
import remarkGfm from 'remark-gfm'
import {
  CloudUploadOutlined,
  DatabaseOutlined,
  DeleteOutlined,
  EyeOutlined,
  ExportOutlined,
  FileTextOutlined,
  PlusOutlined,
  ReloadOutlined,
  SearchOutlined,
  SyncOutlined,
} from '@ant-design/icons'
import {
  createKnowledgeBase,
  deleteKnowledgeDocument,
  getKnowledgeBases,
  getKnowledgeDocumentContentUrl,
  getKnowledgeDocumentPreviewTextUrl,
  getKnowledgeDocuments,
  reindexKnowledgeDocument,
  searchKnowledgeBase,
  uploadKnowledgeDocument,
  type KnowledgeBaseSummary,
  type KnowledgeDocumentStatus,
  type KnowledgeDocumentSummary,
  type KnowledgeSearchResult,
} from '../api/knowledge'

const { Paragraph, Text, Title } = Typography
type KnowledgeView = 'DOCUMENTS' | 'SEARCH'

const STATUS_LABELS: Record<KnowledgeDocumentStatus, string> = {
  QUEUED: '等待处理',
  PROCESSING: '处理中',
  READY: '已就绪',
  FAILED: '处理失败',
}

const STATUS_COLORS: Record<KnowledgeDocumentStatus, string> = {
  QUEUED: 'default',
  PROCESSING: 'processing',
  READY: 'success',
  FAILED: 'error',
}

function formatBytes(value: number): string {
  if (value < 1024) return `${value} B`
  if (value < 1024 * 1024) return `${(value / 1024).toFixed(1)} KB`
  return `${(value / 1024 / 1024).toFixed(1)} MB`
}

function formatDate(value: string | null): string {
  if (!value) return '尚未索引'
  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(new Date(value))
}

function previewType(fileName: string): 'PDF' | 'MARKDOWN' | 'TEXT' | 'DOCX' {
  const normalized = fileName.toLowerCase()
  if (normalized.endsWith('.pdf')) return 'PDF'
  if (normalized.endsWith('.md') || normalized.endsWith('.markdown')) return 'MARKDOWN'
  if (normalized.endsWith('.docx')) return 'DOCX'
  return 'TEXT'
}

export function KnowledgeBaseManager({ readOnly = false }: { readOnly?: boolean }) {
  const { message } = AntdApp.useApp()
  const fileInputRef = useRef<HTMLInputElement>(null)
  const [bases, setBases] = useState<KnowledgeBaseSummary[]>([])
  const [selectedBaseId, setSelectedBaseId] = useState<number | null>(null)
  const [documents, setDocuments] = useState<KnowledgeDocumentSummary[]>([])
  const [view, setView] = useState<KnowledgeView>('DOCUMENTS')
  const [loading, setLoading] = useState(true)
  const [uploading, setUploading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [createOpen, setCreateOpen] = useState(false)
  const [creating, setCreating] = useState(false)
  const [baseName, setBaseName] = useState('')
  const [baseDescription, setBaseDescription] = useState('')
  const [query, setQuery] = useState('')
  const [searching, setSearching] = useState(false)
  const [searchResults, setSearchResults] = useState<KnowledgeSearchResult[]>([])
  const [searched, setSearched] = useState(false)
  const [previewDocument, setPreviewDocument] = useState<KnowledgeDocumentSummary | null>(null)
  const [previewText, setPreviewText] = useState('')
  const [previewLoading, setPreviewLoading] = useState(false)
  const [previewError, setPreviewError] = useState<string | null>(null)

  const selectedBase = bases.find((base) => base.id === selectedBaseId) ?? null
  const processing = documents.some((document) => (
    document.status === 'QUEUED' || document.status === 'PROCESSING'
  ))

  const loadBases = useCallback(async () => {
    const nextBases = await getKnowledgeBases()
    setBases(nextBases)
    setSelectedBaseId((current) => (
      current !== null && nextBases.some((base) => base.id === current)
        ? current
        : (nextBases[0]?.id ?? null)
    ))
  }, [])

  const loadDocuments = useCallback(async (baseId: number, quiet = false) => {
    if (!quiet) setLoading(true)
    try {
      setDocuments(await getKnowledgeDocuments(baseId))
      setError(null)
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : '知识文档加载失败')
    } finally {
      if (!quiet) setLoading(false)
    }
  }, [])

  useEffect(() => {
    void (async () => {
      setLoading(true)
      try {
        await loadBases()
        setError(null)
      } catch (loadError) {
        setError(loadError instanceof Error ? loadError.message : '知识库加载失败')
        setLoading(false)
      }
    })()
  }, [loadBases])

  useEffect(() => {
    if (selectedBaseId !== null) void loadDocuments(selectedBaseId)
  }, [loadDocuments, selectedBaseId])

  useEffect(() => {
    if (!processing || selectedBaseId === null) return undefined
    const timer = window.setInterval(() => {
      void loadDocuments(selectedBaseId, true)
      void loadBases()
    }, 1800)
    return () => window.clearInterval(timer)
  }, [loadBases, loadDocuments, processing, selectedBaseId])

  useEffect(() => {
    if (previewDocument === null || previewType(previewDocument.fileName) === 'PDF') {
      setPreviewText('')
      setPreviewLoading(false)
      setPreviewError(null)
      return undefined
    }

    const controller = new AbortController()
    setPreviewLoading(true)
    setPreviewError(null)
    const previewUrl = previewType(previewDocument.fileName) === 'DOCX'
      ? getKnowledgeDocumentPreviewTextUrl(previewDocument.knowledgeBaseId, previewDocument.id)
      : getKnowledgeDocumentContentUrl(previewDocument.knowledgeBaseId, previewDocument.id)
    void fetch(previewUrl, {
      signal: controller.signal,
      headers: { Accept: 'text/plain, text/markdown' },
    })
      .then(async (response) => {
        if (!response.ok) throw new Error(`文件读取失败（HTTP ${response.status}）`)
        setPreviewText(await response.text())
      })
      .catch((loadError) => {
        if (!(loadError instanceof DOMException && loadError.name === 'AbortError')) {
          setPreviewError(loadError instanceof Error ? loadError.message : '文件读取失败')
        }
      })
      .finally(() => setPreviewLoading(false))
    return () => controller.abort()
  }, [previewDocument])

  const refresh = useCallback(async () => {
    if (selectedBaseId === null) return
    setLoading(true)
    try {
      await Promise.all([loadBases(), loadDocuments(selectedBaseId, true)])
      setError(null)
    } finally {
      setLoading(false)
    }
  }, [loadBases, loadDocuments, selectedBaseId])

  const handleUpload = useCallback(async (file: File) => {
    if (selectedBaseId === null) return
    const extension = file.name.split('.').pop()?.toLowerCase()
    if (!extension || !['pdf', 'md', 'markdown', 'txt', 'docx'].includes(extension)) {
      void message.error('仅支持 PDF、Markdown、TXT 和 DOCX 文档')
      return
    }
    if (file.size > 20 * 1024 * 1024) {
      void message.error('文档不能超过 20 MB')
      return
    }

    setUploading(true)
    setError(null)
    try {
      await uploadKnowledgeDocument(selectedBaseId, file)
      await Promise.all([loadDocuments(selectedBaseId, true), loadBases()])
      void message.success('文档已进入处理队列')
    } catch (uploadError) {
      setError(uploadError instanceof Error ? uploadError.message : '文档上传失败')
    } finally {
      setUploading(false)
      if (fileInputRef.current) fileInputRef.current.value = ''
    }
  }, [loadBases, loadDocuments, message, selectedBaseId])

  const handleCreate = useCallback(async () => {
    if (!baseName.trim()) return
    setCreating(true)
    try {
      const created = await createKnowledgeBase(baseName.trim(), baseDescription.trim())
      await loadBases()
      setSelectedBaseId(created.id)
      setCreateOpen(false)
      setBaseName('')
      setBaseDescription('')
      void message.success('知识库已创建')
    } catch (createError) {
      setError(createError instanceof Error ? createError.message : '知识库创建失败')
    } finally {
      setCreating(false)
    }
  }, [baseDescription, baseName, loadBases, message])

  const runSearch = useCallback(async () => {
    if (selectedBaseId === null || !query.trim()) return
    setSearching(true)
    setError(null)
    try {
      setSearchResults(await searchKnowledgeBase(selectedBaseId, query.trim()))
      setSearched(true)
    } catch (searchError) {
      setError(searchError instanceof Error ? searchError.message : '知识库检索失败')
    } finally {
      setSearching(false)
    }
  }, [query, selectedBaseId])

  const columns = useMemo<TableColumnsType<KnowledgeDocumentSummary>>(() => [
    {
      title: '文档',
      dataIndex: 'fileName',
      key: 'fileName',
      render: (fileName: string, document) => (
        <div className="knowledge-file-cell">
          <span><FileTextOutlined /></span>
          <div>
            <Text strong>{fileName}</Text>
            <Text type="secondary">{formatBytes(document.sizeBytes)}</Text>
          </div>
        </div>
      ),
    },
    {
      title: '状态',
      dataIndex: 'status',
      key: 'status',
      width: 170,
      render: (status: KnowledgeDocumentStatus, document) => (
        <div className="knowledge-status-cell">
          <Tag color={STATUS_COLORS[status]} icon={status === 'PROCESSING' ? <SyncOutlined spin /> : undefined}>
            {STATUS_LABELS[status]}
          </Tag>
          {(status === 'PROCESSING' || status === 'QUEUED') && (
            <Progress percent={document.progress} size="small" showInfo={false} />
          )}
          {status === 'FAILED' && document.errorMessage && (
            <Tooltip title={document.errorMessage}><Text type="danger">查看原因</Text></Tooltip>
          )}
        </div>
      ),
    },
    {
      title: '分块',
      dataIndex: 'chunkCount',
      key: 'chunkCount',
      width: 88,
      render: (value: number) => <Text>{value}</Text>,
    },
    {
      title: '索引时间',
      dataIndex: 'indexedAt',
      key: 'indexedAt',
      width: 140,
      render: (value: string | null) => <Text type="secondary">{formatDate(value)}</Text>,
    },
    {
      title: '',
      key: 'actions',
      width: 132,
      render: (_, document) => (
        <Space size={2}>
          <Tooltip title="预览文档">
            <Button
              type="text"
              icon={<EyeOutlined />}
              aria-label={`预览 ${document.fileName}`}
              onClick={() => setPreviewDocument(document)}
            />
          </Tooltip>
          {!readOnly && <Tooltip title="重新索引">
            <Button
              type="text"
              icon={<ReloadOutlined />}
              aria-label={`重新索引 ${document.fileName}`}
              disabled={document.status === 'PROCESSING' || document.status === 'QUEUED'}
              onClick={() => void (async () => {
                if (selectedBaseId === null) return
                await reindexKnowledgeDocument(selectedBaseId, document.id)
                await loadDocuments(selectedBaseId, true)
              })()}
            />
          </Tooltip>}
          {!readOnly && <Popconfirm
            title="删除文档"
            description="文档与对应向量将同时删除。"
            okText="删除"
            cancelText="取消"
            okButtonProps={{ danger: true }}
            onConfirm={() => void (async () => {
              if (selectedBaseId === null) return
              await deleteKnowledgeDocument(selectedBaseId, document.id)
              await Promise.all([loadDocuments(selectedBaseId, true), loadBases()])
              void message.success('文档已删除')
            })()}
          >
            <Tooltip title="删除文档">
              <Button
                type="text"
                danger
                icon={<DeleteOutlined />}
                aria-label={`删除 ${document.fileName}`}
              />
            </Tooltip>
          </Popconfirm>}
        </Space>
      ),
    },
  ], [loadBases, loadDocuments, message, readOnly, selectedBaseId])

  return (
    <main className="knowledge-manager">
      <header className="knowledge-page-header">
        <div><Title level={2}>知识库</Title></div>
        <Space>
          {!readOnly && <Button icon={<PlusOutlined />} onClick={() => setCreateOpen(true)}>新建知识库</Button>}
          <input
            ref={fileInputRef}
            type="file"
            hidden
            accept=".pdf,.md,.markdown,.txt,.docx"
            onChange={(event) => {
              const file = event.target.files?.[0]
              if (file) void handleUpload(file)
            }}
          />
          {!readOnly && <Button
            type="primary"
            icon={<CloudUploadOutlined />}
            loading={uploading}
            disabled={selectedBaseId === null}
            onClick={() => fileInputRef.current?.click()}
          >
            上传文档
          </Button>}
        </Space>
      </header>

      <section className="knowledge-content">
        <div className="knowledge-summary-band">
          <span className="knowledge-summary-icon"><DatabaseOutlined /></span>
          <div>
            <Text strong>{selectedBase?.name ?? '知识库未选择'}</Text>
            <Text type="secondary">{selectedBase?.description ?? '暂无说明'}</Text>
          </div>
          <div className="knowledge-summary-metrics">
            <span><strong>{selectedBase?.documentCount ?? 0}</strong><small>文档</small></span>
            <span><strong>{selectedBase?.readyDocumentCount ?? 0}</strong><small>已就绪</small></span>
            <span><strong>{selectedBase?.processingDocumentCount ?? 0}</strong><small>处理中</small></span>
          </div>
        </div>

        {error && (
          <Alert
            className="knowledge-alert"
            type="error"
            showIcon
            title={error}
            action={<Button size="small" danger onClick={() => void refresh()}>重新加载</Button>}
          />
        )}

        <div className="knowledge-toolbar">
          <Select
            value={selectedBaseId}
            aria-label="选择知识库"
            options={bases.map((base) => ({ value: base.id, label: base.name }))}
            onChange={(value) => {
              setSelectedBaseId(value)
              setSearchResults([])
              setSearched(false)
            }}
          />
          <Segmented<KnowledgeView>
            value={view}
            options={[
              { value: 'DOCUMENTS', label: '文档' },
              { value: 'SEARCH', label: '检索测试' },
            ]}
            onChange={setView}
          />
          <Button type="text" icon={<ReloadOutlined spin={loading} />} onClick={() => void refresh()}>
            刷新
          </Button>
        </div>

        {view === 'DOCUMENTS' ? (
          <div className="knowledge-table-shell">
            {loading && documents.length === 0 ? (
              <div className="knowledge-loading"><Spin /><Text type="secondary">正在读取知识文档</Text></div>
            ) : (
              <Table<KnowledgeDocumentSummary>
                rowKey="id"
                columns={columns}
                dataSource={documents}
                pagination={false}
                scroll={{ x: 760 }}
                locale={{
                  emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="还没有知识文档" />,
                }}
              />
            )}
          </div>
        ) : previewDocument && previewType(previewDocument.fileName) === 'DOCX' ? (
          <article className="knowledge-docx-preview">{previewText}</article>
        ) : (
          <div className="knowledge-search-workbench">
            <div className="knowledge-search-form">
              <Input.TextArea
                value={query}
                autoSize={{ minRows: 3, maxRows: 6 }}
                placeholder="输入要验证的检索问题"
                aria-label="检索问题"
                onChange={(event) => setQuery(event.target.value)}
                onPressEnter={(event) => {
                  if (!event.shiftKey) {
                    event.preventDefault()
                    void runSearch()
                  }
                }}
              />
              <Button
                type="primary"
                icon={<SearchOutlined />}
                loading={searching}
                disabled={!query.trim()}
                onClick={() => void runSearch()}
              >
                运行检索
              </Button>
            </div>

            <div className="knowledge-search-results">
              {!searched && !searching ? (
                <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="输入问题后查看命中片段" />
              ) : searchResults.length === 0 && !searching ? (
                <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="没有达到相似度阈值的片段" />
              ) : (
                searchResults.map((result, index) => (
                  <article className="knowledge-result" key={result.chunkId}>
                    <div className="knowledge-result-rank">{index + 1}</div>
                    <div className="knowledge-result-main">
                      <div className="knowledge-result-meta">
                        <Text strong>{result.fileName}</Text>
                        {result.pageNumber !== null && <Text type="secondary">第 {result.pageNumber} 页</Text>}
                        <Tag color={result.score >= 0.75 ? 'success' : 'blue'}>
                          {(result.score * 100).toFixed(1)}%
                        </Tag>
                      </div>
                      <Paragraph ellipsis={{ rows: 5, expandable: true, symbol: '展开' }}>
                        {result.excerpt}
                      </Paragraph>
                    </div>
                  </article>
                ))
              )}
            </div>
          </div>
        )}
      </section>

      <Drawer
        rootClassName={`knowledge-preview-drawer${
          previewDocument && previewType(previewDocument.fileName) === 'PDF'
            ? ' knowledge-preview-drawer-pdf'
            : ''
        }`}
        size="min(920px, 92vw)"
        open={previewDocument !== null}
        destroyOnHidden
        title={previewDocument ? (
          <div className="knowledge-preview-title">
            <FileTextOutlined />
            <div>
              <Text strong>{previewDocument.fileName}</Text>
              <Text type="secondary">
                {formatBytes(previewDocument.sizeBytes)} · {previewType(previewDocument.fileName)}
              </Text>
            </div>
          </div>
        ) : null}
        extra={previewDocument && (
          <Tooltip title="在新窗口打开">
            <Button
              type="text"
              icon={<ExportOutlined />}
              aria-label="在新窗口打开文档"
              onClick={() => window.open(
                getKnowledgeDocumentContentUrl(previewDocument.knowledgeBaseId, previewDocument.id),
                '_blank',
                'noopener,noreferrer',
              )}
            />
          </Tooltip>
        )}
        onClose={() => setPreviewDocument(null)}
      >
        {previewDocument && previewType(previewDocument.fileName) === 'PDF' ? (
          <iframe
            className="knowledge-pdf-preview"
            title={`预览 ${previewDocument.fileName}`}
            src={getKnowledgeDocumentContentUrl(previewDocument.knowledgeBaseId, previewDocument.id)}
          />
        ) : previewLoading ? (
          <div className="knowledge-preview-loading"><Spin /><Text type="secondary">正在读取文件</Text></div>
        ) : previewError ? (
          <Alert type="error" showIcon title={previewError} />
        ) : previewDocument && previewType(previewDocument.fileName) === 'MARKDOWN' ? (
          <article className="knowledge-markdown-preview">
            <ReactMarkdown
              remarkPlugins={[remarkGfm]}
              components={{
                a: ({ node: _node, ...props }) => (
                  <a {...props} target="_blank" rel="noreferrer" />
                ),
              }}
            >
              {previewText}
            </ReactMarkdown>
          </article>
        ) : (
          <pre className="knowledge-text-preview">{previewText}</pre>
        )}
      </Drawer>

      <Modal
        title="新建知识库"
        open={createOpen}
        okText="创建"
        cancelText="取消"
        confirmLoading={creating}
        okButtonProps={{ disabled: !baseName.trim() }}
        onOk={() => void handleCreate()}
        onCancel={() => setCreateOpen(false)}
      >
        <Form layout="vertical">
          <Form.Item label="名称" required>
            <Input value={baseName} maxLength={160} onChange={(event) => setBaseName(event.target.value)} />
          </Form.Item>
          <Form.Item label="说明">
            <Input.TextArea
              value={baseDescription}
              maxLength={500}
              autoSize={{ minRows: 3, maxRows: 5 }}
              onChange={(event) => setBaseDescription(event.target.value)}
            />
          </Form.Item>
        </Form>
      </Modal>
    </main>
  )
}
