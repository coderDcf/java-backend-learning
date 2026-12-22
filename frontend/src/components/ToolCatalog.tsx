import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  Alert,
  Button,
  Empty,
  Input,
  Segmented,
  Spin,
  Tag,
  Typography,
} from 'antd'
import {
  ApiOutlined,
  CodeOutlined,
  ReloadOutlined,
  SearchOutlined,
  ToolOutlined,
} from '@ant-design/icons'
import { getTools, type ToolDefinitionDetails } from '../api/tools'
import { getToolDisplayName } from '../utils/toolLabels'
import { useAgentWorkspace } from '../contexts/AgentWorkspaceContext'

const { Text, Title } = Typography

type ParameterFilter = 'ALL' | 'WITH_PARAMETERS' | 'NO_PARAMETERS'

interface SchemaProperty {
  type?: string
  description?: string
}

interface ToolInputSchema {
  properties?: Record<string, SchemaProperty>
  required?: string[]
}

function parseInputSchema(value: string): ToolInputSchema {
  try {
    return JSON.parse(value) as ToolInputSchema
  } catch {
    return {}
  }
}

function parameterCount(tool: ToolDefinitionDetails): number {
  return Object.keys(parseInputSchema(tool.inputSchema).properties ?? {}).length
}

function sourceLabel(sourceType: string): string {
  return sourceType === 'LOCAL' ? '本地工具' : sourceType
}

export function ToolCatalog() {
  const { selectedAgent } = useAgentWorkspace()
  const [tools, setTools] = useState<ToolDefinitionDetails[]>([])
  const [selectedName, setSelectedName] = useState('')
  const [query, setQuery] = useState('')
  const [filter, setFilter] = useState<ParameterFilter>('ALL')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const loadTools = useCallback(async () => {
    if (!selectedAgent) {
      setTools([])
      setLoading(false)
      return
    }
    setLoading(true)
    setError(null)
    try {
      const nextTools = await getTools(selectedAgent.id)
      setTools(nextTools)
      setSelectedName((current) => (
        nextTools.some((tool) => tool.name === current) ? current : (nextTools[0]?.name ?? '')
      ))
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : '工具目录加载失败')
    } finally {
      setLoading(false)
    }
  }, [selectedAgent])

  useEffect(() => {
    void loadTools()
  }, [loadTools])

  const filteredTools = useMemo(() => {
    const normalizedQuery = query.trim().toLowerCase()
    return tools.filter((tool) => {
      const count = parameterCount(tool)
      const matchesFilter = filter === 'ALL'
        || (filter === 'WITH_PARAMETERS' && count > 0)
        || (filter === 'NO_PARAMETERS' && count === 0)
      const matchesQuery = !normalizedQuery
        || tool.name.toLowerCase().includes(normalizedQuery)
        || getToolDisplayName(tool.name).toLowerCase().includes(normalizedQuery)
        || tool.description.toLowerCase().includes(normalizedQuery)
      return matchesFilter && matchesQuery
    })
  }, [filter, query, tools])

  const selectedTool = filteredTools.find((tool) => tool.name === selectedName)
    ?? filteredTools[0]
    ?? null
  const selectedSchema = selectedTool ? parseInputSchema(selectedTool.inputSchema) : null
  const selectedProperties = Object.entries(selectedSchema?.properties ?? {})
  const requiredParameters = new Set(selectedSchema?.required ?? [])
  const parameterizedCount = tools.filter((tool) => parameterCount(tool) > 0).length

  return (
    <main className="tool-catalog">
      <header className="tool-page-header">
        <div>
          <Title level={2}>工具目录</Title>
        </div>
        <Button
          icon={<ReloadOutlined spin={loading} />}
          disabled={loading}
          onClick={() => void loadTools()}
        >
          刷新目录
        </Button>
      </header>

      <section className="tool-catalog-content">
        <div className="tool-summary-band">
          <span className="tool-summary-icon"><ToolOutlined /></span>
          <div>
            <Text strong>{tools.length} 个可用工具</Text>
            <Text type="secondary">{parameterizedCount} 个工具需要输入参数</Text>
          </div>
          <Tag color="processing" icon={<ApiOutlined />}>已连接</Tag>
        </div>

        {error && (
          <Alert
            className="tool-catalog-alert"
            type="error"
            showIcon
            title={error}
            action={<Button size="small" danger onClick={() => void loadTools()}>重新加载</Button>}
          />
        )}

        <div className="tool-catalog-toolbar">
          <Input
            allowClear
            value={query}
            prefix={<SearchOutlined />}
            placeholder="搜索工具名称或用途"
            aria-label="搜索工具"
            onChange={(event) => setQuery(event.target.value)}
          />
          <Segmented<ParameterFilter>
            value={filter}
            options={[
              { value: 'ALL', label: '全部' },
              { value: 'WITH_PARAMETERS', label: '有参数' },
              { value: 'NO_PARAMETERS', label: '无参数' },
            ]}
            onChange={setFilter}
          />
        </div>

        <div className="tool-workbench">
          <aside className="tool-directory" aria-label="工具列表">
            <div className="tool-directory-heading">
              <Text strong>已注册工具</Text>
              <Text type="secondary">{filteredTools.length}</Text>
            </div>

            {loading && tools.length === 0 ? (
              <div className="tool-catalog-loading">
                <Spin />
                <Text type="secondary">正在读取工具定义</Text>
              </div>
            ) : filteredTools.length === 0 ? (
              <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="没有匹配的工具" />
            ) : (
              <div className="tool-directory-list">
                {filteredTools.map((tool) => {
                  const count = parameterCount(tool)
                  return (
                    <button
                      className={`tool-directory-item${selectedTool?.name === tool.name ? ' is-selected' : ''}`}
                      key={tool.name}
                      type="button"
                      onClick={() => setSelectedName(tool.name)}
                    >
                      <span className="tool-directory-item-icon"><ToolOutlined /></span>
                      <span className="tool-directory-item-copy">
                        <span>{getToolDisplayName(tool.name)}</span>
                        <span>{count === 0 ? '无需参数' : `${count} 个参数`}</span>
                      </span>
                    </button>
                  )
                })}
              </div>
            )}
          </aside>

          <section className="tool-definition" aria-live="polite">
            {!selectedTool ? (
              <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="选择一个工具查看定义" />
            ) : (
              <>
                <header className="tool-definition-header">
                  <div className="tool-definition-title">
                    <span><CodeOutlined /></span>
                    <div>
                      <Title level={3}>{getToolDisplayName(selectedTool.name)}</Title>
                      <Text code>{selectedTool.name}</Text>
                    </div>
                  </div>
                  <Tag color="blue">{sourceLabel(selectedTool.sourceType)}</Tag>
                </header>

                <Text className="tool-definition-description">{selectedTool.description}</Text>

                <div className="tool-parameter-section">
                  <div className="tool-section-heading">
                    <Text strong>输入参数</Text>
                    <Text type="secondary">{selectedProperties.length}</Text>
                  </div>

                  {selectedProperties.length === 0 ? (
                    <div className="tool-no-parameters">
                      <Text type="secondary">调用时不需要提供参数</Text>
                    </div>
                  ) : (
                    <div className="tool-parameter-list">
                      {selectedProperties.map(([name, property]) => (
                        <div className="tool-parameter-row" key={name}>
                          <div>
                            <Text code>{name}</Text>
                            {requiredParameters.has(name) && <Tag color="gold">必填</Tag>}
                          </div>
                          <Text type="secondary">{property.type ?? 'string'}</Text>
                          <Text>{property.description || '暂无参数说明'}</Text>
                        </div>
                      ))}
                    </div>
                  )}
                </div>

                <details className="tool-schema-details">
                  <summary>查看输入 Schema</summary>
                  <pre>{JSON.stringify(parseInputSchema(selectedTool.inputSchema), null, 2)}</pre>
                </details>
              </>
            )}
          </section>
        </div>
      </section>
    </main>
  )
}
