import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  App as AntdApp,
  Alert,
  Button,
  Descriptions,
  Empty,
  Form,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Segmented,
  Select,
  Space,
  Spin,
  Switch,
  Table,
  Tag,
  Tooltip,
  Typography,
  type TableColumnsType,
} from 'antd'
import type { Rule, RuleObject } from 'antd/es/form'
import {
  ApiOutlined,
  ArrowLeftOutlined,
  DeleteOutlined,
  EditOutlined,
  LinkOutlined,
  PlusOutlined,
  PlayCircleOutlined,
  ReloadOutlined,
  SearchOutlined,
} from '@ant-design/icons'
import {
  callMcpTool,
  createMcpServer,
  deleteMcpServer,
  getMcpServers,
  testMcpServer,
  updateMcpServer,
  updateMcpServerStatus,
  type McpConnectionTestResult,
  type McpServerDetails,
  type McpServerInput,
  type McpToolCallResult,
  type McpToolDefinition,
} from '../api/mcpServers'

const { Text, Title } = Typography
const { TextArea } = Input
type StatusFilter = 'ALL' | 'ACTIVE' | 'INACTIVE'

interface ToolSchemaProperty {
  type?: string
  title?: string
  description?: string
  default?: unknown
  enum?: unknown[]
}

interface ToolInputSchema {
  properties?: Record<string, ToolSchemaProperty>
  required?: string[]
}

export function McpServerManagement() {
  const { message } = AntdApp.useApp()
  const [form] = Form.useForm<McpServerInput>()
  const [toolForm] = Form.useForm<Record<string, unknown>>()
  const authType = Form.useWatch('authType', form)
  const [servers, setServers] = useState<McpServerDetails[]>([])
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [saving, setSaving] = useState(false)
  const [testingId, setTestingId] = useState<number | null>(null)
  const [statusId, setStatusId] = useState<number | null>(null)
  const [deletingId, setDeletingId] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [query, setQuery] = useState('')
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('ALL')
  const [editingServer, setEditingServer] = useState<McpServerDetails | null>(null)
  const [editorOpen, setEditorOpen] = useState(false)
  const [testResult, setTestResult] = useState<McpConnectionTestResult | null>(null)
  const [selectedToolName, setSelectedToolName] = useState<string | null>(null)
  const [callingTool, setCallingTool] = useState(false)
  const [toolCallResult, setToolCallResult] = useState<McpToolCallResult | null>(null)

  const selectedTool = testResult?.tools.find((tool) => tool.name === selectedToolName) ?? null
  const selectedToolSchema = useMemo(
    () => selectedTool ? parseToolSchema(selectedTool.inputSchema) : null,
    [selectedTool],
  )

  const loadServers = useCallback(async (refresh = false) => {
    refresh ? setRefreshing(true) : setLoading(true)
    setError(null)
    try {
      setServers(await getMcpServers())
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : 'MCP 服务列表加载失败')
    } finally {
      setLoading(false)
      setRefreshing(false)
    }
  }, [])

  useEffect(() => {
    void loadServers()
  }, [loadServers])

  useEffect(() => {
    if (!editorOpen) return
    if (editingServer) {
      form.setFieldsValue({
        key: editingServer.key,
        name: editingServer.name,
        endpoint: editingServer.endpoint,
        transport: editingServer.transport,
        authType: editingServer.authType,
        credentialRef: editingServer.credentialRef,
        enabled: editingServer.enabled,
      })
      return
    }
    form.resetFields()
    form.setFieldsValue({
      key: '',
      name: '',
      endpoint: '',
      transport: 'STREAMABLE_HTTP',
      authType: 'NONE',
      credentialRef: null,
      enabled: true,
    })
  }, [editingServer, editorOpen, form])

  useEffect(() => {
    if (!selectedTool) return
    toolForm.resetFields()
    toolForm.setFieldsValue(defaultToolArguments(parseToolSchema(selectedTool.inputSchema)))
  }, [selectedTool, toolForm])

  const filteredServers = useMemo(() => {
    const normalizedQuery = query.trim().toLowerCase()
    return servers.filter((server) => {
      const matchesStatus = statusFilter === 'ALL'
        || (statusFilter === 'ACTIVE' ? server.enabled : !server.enabled)
      const matchesQuery = !normalizedQuery
        || [server.name, server.key, server.endpoint]
          .some((value) => value.toLowerCase().includes(normalizedQuery))
      return matchesStatus && matchesQuery
    })
  }, [query, servers, statusFilter])

  const openCreate = () => {
    setEditingServer(null)
    setEditorOpen(true)
  }

  const openEdit = (server: McpServerDetails) => {
    setEditingServer(server)
    setEditorOpen(true)
  }

  const saveServer = async () => {
    let values: McpServerInput
    try {
      values = await form.validateFields()
    } catch {
      return
    }

    setSaving(true)
    try {
      const input: McpServerInput = {
        ...values,
        credentialRef: values.authType === 'BEARER' ? values.credentialRef?.trim() : null,
      }
      const saved = editingServer
        ? await updateMcpServer(editingServer.id, input)
        : await createMcpServer(input)
      setServers((current) => editingServer
        ? current.map((server) => server.id === saved.id ? saved : server)
        : [saved, ...current])
      setEditorOpen(false)
      void message.success(editingServer ? 'MCP 服务已更新' : 'MCP 服务已创建')
    } catch (saveError) {
      void message.error(saveError instanceof Error ? saveError.message : 'MCP 服务保存失败')
    } finally {
      setSaving(false)
    }
  }

  const changeStatus = async (server: McpServerDetails, enabled: boolean) => {
    setStatusId(server.id)
    try {
      const updated = await updateMcpServerStatus(server.id, enabled)
      setServers((current) => current.map((item) => item.id === updated.id ? updated : item))
      void message.success(enabled ? 'MCP 服务已启用' : 'MCP 服务已停用')
    } catch (statusError) {
      void message.error(statusError instanceof Error ? statusError.message : 'MCP 服务状态更新失败')
    } finally {
      setStatusId(null)
    }
  }

  const testConnection = async (server: McpServerDetails) => {
    setTestingId(server.id)
    try {
      const result = await testMcpServer(server.id)
      setTestResult(result)
      setSelectedToolName(null)
      setToolCallResult(null)
      void message.success('MCP 连接成功')
    } catch (testError) {
      void message.error(testError instanceof Error ? testError.message : 'MCP 连接失败')
    } finally {
      setTestingId(null)
    }
  }

  const selectTool = (toolName: string) => {
    const tool = testResult?.tools.find((item) => item.name === toolName)
    if (!tool) return
    setSelectedToolName(toolName)
    setToolCallResult(null)
  }

  const executeTool = async () => {
    if (!testResult || !selectedTool || !selectedToolSchema) return
    let values: Record<string, unknown>
    try {
      values = await toolForm.validateFields()
    } catch {
      return
    }

    setCallingTool(true)
    setToolCallResult(null)
    try {
      const argumentsValue = normalizeToolArguments(values, selectedToolSchema)
      const result = await callMcpTool(testResult.serverId, selectedTool.name, argumentsValue)
      setToolCallResult(result)
      if (result.error) {
        void message.warning('MCP 工具返回了错误结果')
      } else {
        void message.success('MCP 工具调用成功')
      }
    } catch (callError) {
      void message.error(callError instanceof Error ? callError.message : 'MCP 工具调用失败')
    } finally {
      setCallingTool(false)
    }
  }

  const closeTestResult = () => {
    setTestResult(null)
    setSelectedToolName(null)
    setToolCallResult(null)
  }

  const removeServer = async (server: McpServerDetails) => {
    setDeletingId(server.id)
    try {
      await deleteMcpServer(server.id)
      setServers((current) => current.filter((item) => item.id !== server.id))
      void message.success('MCP 服务已删除')
    } catch (deleteError) {
      void message.error(deleteError instanceof Error ? deleteError.message : 'MCP 服务删除失败')
    } finally {
      setDeletingId(null)
    }
  }

  const columns: TableColumnsType<McpServerDetails> = [
    {
      title: 'MCP 服务',
      key: 'server',
      width: 390,
      render: (_, server) => (
        <div className="mcp-name-cell">
          <span className="mcp-row-icon"><ApiOutlined /></span>
          <div>
            <Space size={6} wrap>
              <Text strong>{server.name}</Text>
              {!server.configured && <Tag color="warning">缺少凭证</Tag>}
            </Space>
            <Text type="secondary" code>{server.key}</Text>
            <Tooltip title={server.endpoint} placement="bottomLeft">
              <Text type="secondary" className="mcp-endpoint">{server.endpoint}</Text>
            </Tooltip>
          </div>
        </div>
      ),
    },
    {
      title: '连接',
      key: 'connection',
      width: 190,
      render: (_, server) => (
        <Space orientation="vertical" size={3}>
          <Text>Streamable HTTP</Text>
          <Text type="secondary">
            {server.authType === 'BEARER' ? `Bearer · ${server.credentialRef}` : '无需鉴权'}
          </Text>
        </Space>
      ),
    },
    {
      title: '已绑定',
      dataIndex: 'agentCount',
      key: 'agentCount',
      width: 105,
      render: (agentCount: number) => <Text>{agentCount} 个 Agent</Text>,
    },
    {
      title: '状态',
      key: 'enabled',
      width: 120,
      render: (_, server) => (
        <Space size={8}>
          <Switch
            size="small"
            checked={server.enabled}
            loading={statusId === server.id}
            aria-label={`${server.enabled ? '停用' : '启用'} ${server.name}`}
            onChange={(checked) => void changeStatus(server, checked)}
          />
          <Text type={server.enabled ? undefined : 'secondary'}>{server.enabled ? '启用' : '停用'}</Text>
        </Space>
      ),
    },
    {
      title: '更新时间',
      dataIndex: 'updatedAt',
      key: 'updatedAt',
      width: 145,
      render: (value: string) => <Text type="secondary">{formatDateTime(value)}</Text>,
    },
    {
      title: '操作',
      key: 'actions',
      width: 132,
      fixed: 'right',
      render: (_, server) => (
        <Space size={2}>
          <Tooltip title={!server.enabled
            ? '请先启用服务'
            : !server.configured ? '凭证环境变量尚未配置' : '测试连接'}>
            <span>
              <Button
                type="text"
                icon={<LinkOutlined spin={testingId === server.id} />}
                disabled={!server.enabled || !server.configured}
                aria-label={`测试 ${server.name} 连接`}
                onClick={() => void testConnection(server)}
              />
            </span>
          </Tooltip>
          <Tooltip title="编辑 MCP 服务">
            <Button
              type="text"
              icon={<EditOutlined />}
              aria-label={`编辑 ${server.name}`}
              onClick={() => openEdit(server)}
            />
          </Tooltip>
          <Popconfirm
            title={`删除 ${server.name}？`}
            description={server.agentCount > 0 ? '请先从所有 Agent 中解除绑定。' : '删除后无法恢复。'}
            okText="删除"
            cancelText="取消"
            okButtonProps={{ danger: true, loading: deletingId === server.id }}
            onConfirm={() => void removeServer(server)}
          >
            <Tooltip title={server.agentCount > 0 ? '已绑定 Agent，不能删除' : '删除 MCP 服务'}>
              <span>
                <Button
                  type="text"
                  danger
                  disabled={server.agentCount > 0}
                  icon={<DeleteOutlined />}
                  aria-label={`删除 ${server.name}`}
                />
              </span>
            </Tooltip>
          </Popconfirm>
        </Space>
      ),
    },
  ]

  return (
    <main className="mcp-management">
      <header className="mcp-page-header">
        <div>
          <Text type="secondary">外部能力</Text>
          <Title level={2}>MCP 管理</Title>
        </div>
        <Space>
          <Tooltip title="刷新 MCP 服务">
            <Button
              icon={<ReloadOutlined spin={refreshing} />}
              loading={refreshing}
              aria-label="刷新 MCP 服务"
              onClick={() => void loadServers(true)}
            />
          </Tooltip>
          <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>添加 MCP 服务</Button>
        </Space>
      </header>

      <section className="mcp-management-content">
        {error && (
          <Alert
            className="mcp-alert"
            type="error"
            showIcon
            title={error}
            action={<Button size="small" danger onClick={() => void loadServers()}>重新加载</Button>}
          />
        )}

        <div className="mcp-summary-band">
          <span className="mcp-summary-icon"><ApiOutlined /></span>
          <div>
            <Text strong>{servers.length} 个 MCP 服务</Text>
            <Text type="secondary">{servers.filter((server) => server.configured && server.enabled).length} 个可连接</Text>
          </div>
          <div className="mcp-summary-metrics">
            <span><Text type="secondary">已绑定</Text><Text strong>{servers.reduce((sum, server) => sum + server.agentCount, 0)}</Text></span>
            <span><Text type="secondary">待配置</Text><Text strong>{servers.filter((server) => !server.configured).length}</Text></span>
          </div>
        </div>

        <div className="mcp-toolbar">
          <Input
            allowClear
            prefix={<SearchOutlined />}
            placeholder="搜索名称、标识或地址"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
          <Segmented<StatusFilter>
            value={statusFilter}
            options={[
              { value: 'ALL', label: `全部 ${servers.length}` },
              { value: 'ACTIVE', label: `启用 ${servers.filter((server) => server.enabled).length}` },
              { value: 'INACTIVE', label: `停用 ${servers.filter((server) => !server.enabled).length}` },
            ]}
            onChange={setStatusFilter}
          />
        </div>

        <div className="mcp-table-shell">
          {loading ? (
            <div className="mcp-loading"><Spin size="large" /><Text type="secondary">正在读取 MCP 服务</Text></div>
          ) : (
            <Table<McpServerDetails>
              rowKey="id"
              columns={columns}
              dataSource={filteredServers}
              pagination={{ pageSize: 10, hideOnSinglePage: true }}
              scroll={{ x: 1080 }}
              locale={{
                emptyText: (
                  <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="没有符合条件的 MCP 服务">
                    {!query && statusFilter === 'ALL' && (
                      <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>添加 MCP 服务</Button>
                    )}
                  </Empty>
                ),
              }}
            />
          )}
        </div>
      </section>

      <Modal
        className="mcp-editor-modal"
        open={editorOpen}
        title={editingServer ? '编辑 MCP 服务' : '添加 MCP 服务'}
        okText={editingServer ? '保存更改' : '添加服务'}
        cancelText="取消"
        confirmLoading={saving}
        width={700}
        destroyOnHidden
        onOk={() => void saveServer()}
        onCancel={() => setEditorOpen(false)}
      >
        <Form<McpServerInput> form={form} layout="vertical" requiredMark={false}>
          <div className="mcp-form-grid">
            <Form.Item
              label="名称"
              name="name"
              rules={[{ required: true, whitespace: true, message: '请输入 MCP 服务名称' }, { max: 160 }]}
            >
              <Input placeholder="例如：联网搜索" />
            </Form.Item>
            <Form.Item
              label="唯一标识"
              name="key"
              rules={[
                { required: true, whitespace: true, message: '请输入 MCP 服务标识' },
                { min: 3, max: 100 },
                { pattern: /^[a-z0-9]+(?:-[a-z0-9]+)*$/, message: '只能包含小写字母、数字和单个连字符' },
              ]}
            >
              <Input disabled={Boolean(editingServer)} placeholder="web-search" />
            </Form.Item>
          </div>

          <Form.Item
            label="SDK 调用地址"
            name="endpoint"
            rules={[
              { required: true, whitespace: true, message: '请输入 MCP 服务地址' },
              { type: 'url', message: '请输入有效的 HTTP 或 HTTPS 地址' },
            ]}
          >
            <Input placeholder="https://example.com/mcp" />
          </Form.Item>

          <div className="mcp-form-grid mcp-form-grid-connection">
            <Form.Item label="传输协议" name="transport" rules={[{ required: true }]}>
              <Select options={[{ value: 'STREAMABLE_HTTP', label: 'Streamable HTTP' }]} />
            </Form.Item>
            <Form.Item label="鉴权方式" name="authType" rules={[{ required: true }]}>
              <Select options={[
                { value: 'NONE', label: '无需鉴权' },
                { value: 'BEARER', label: 'Bearer Token' },
              ]} />
            </Form.Item>
            <Form.Item label="状态" name="enabled" valuePropName="checked">
              <Switch checkedChildren="启用" unCheckedChildren="停用" />
            </Form.Item>
          </div>

          {authType === 'BEARER' && (
            <Form.Item
              label="凭证环境变量"
              name="credentialRef"
              extra="填写环境变量名，不要填写真实 Token"
              rules={[
                { required: true, whitespace: true, message: '请输入凭证环境变量名' },
                { pattern: /^[A-Za-z_][A-Za-z0-9_.-]*$/, message: '环境变量名格式不正确' },
              ]}
            >
              <Input placeholder="DASHSCOPE_API_KEY" />
            </Form.Item>
          )}
        </Form>
      </Modal>

      <Modal
        className="mcp-test-modal"
        open={Boolean(testResult)}
        title={selectedTool ? '调用 MCP 工具' : '连接测试结果'}
        footer={selectedTool ? (
          <>
            <Button icon={<ArrowLeftOutlined />} onClick={() => {
              setSelectedToolName(null)
              setToolCallResult(null)
            }}>
              返回工具列表
            </Button>
            <Button
              type="primary"
              icon={<PlayCircleOutlined />}
              loading={callingTool}
              onClick={() => void executeTool()}
            >
              执行调用
            </Button>
          </>
        ) : <Button type="primary" onClick={closeTestResult}>完成</Button>}
        width={760}
        onCancel={closeTestResult}
      >
        {testResult && !selectedTool && (
          <>
            <Descriptions size="small" column={2} bordered>
              <Descriptions.Item label="服务">{testResult.serverName}</Descriptions.Item>
              <Descriptions.Item label="协议版本">{testResult.protocolVersion}</Descriptions.Item>
              <Descriptions.Item label="服务实现">{testResult.implementationName ?? '-'}</Descriptions.Item>
              <Descriptions.Item label="实现版本">{testResult.implementationVersion ?? '-'}</Descriptions.Item>
            </Descriptions>
            <div className="mcp-test-tools-heading">
              <Text strong>发现的工具</Text>
              <Tag color="success">{testResult.tools.length}</Tag>
            </div>
            <Table
              size="small"
              rowKey="name"
              pagination={false}
              dataSource={testResult.tools}
              locale={{ emptyText: '服务没有公开工具' }}
              columns={[
                { title: '工具名', dataIndex: 'name', key: 'name', width: 220, render: (name: string) => <Text code>{name}</Text> },
                { title: '说明', dataIndex: 'description', key: 'description' },
                {
                  title: '操作',
                  key: 'action',
                  width: 82,
                  render: (_: unknown, tool: McpToolDefinition) => (
                    <Button
                      type="link"
                      icon={<PlayCircleOutlined />}
                      onClick={() => selectTool(tool.name)}
                    >
                      调用
                    </Button>
                  ),
                },
              ]}
            />
          </>
        )}

        {testResult && selectedTool && selectedToolSchema && (
          <div className="mcp-tool-call">
            <Form layout="vertical" requiredMark={false}>
              <Form.Item label="工具">
                <Select
                  value={selectedTool.name}
                  options={testResult.tools.map((tool) => ({
                    value: tool.name,
                    label: tool.name,
                  }))}
                  onChange={selectTool}
                />
              </Form.Item>
            </Form>

            <div className="mcp-tool-call-heading">
              <div>
                <Text strong>{selectedTool.name}</Text>
                <Text type="secondary">{selectedTool.description}</Text>
              </div>
              <Tag>{Object.keys(selectedToolSchema.properties ?? {}).length} 个参数</Tag>
            </div>

            <Alert
              className="mcp-tool-call-warning"
              type="warning"
              showIcon
              title="执行后会向远程 MCP 服务发起真实工具调用"
            />

            <Form<Record<string, unknown>>
              form={toolForm}
              layout="vertical"
              requiredMark={false}
              className="mcp-tool-arguments"
            >
              {Object.entries(selectedToolSchema.properties ?? {}).map(([name, property]) => (
                <Form.Item
                  key={name}
                  label={property.title || name}
                  name={name}
                  extra={property.description}
                  valuePropName={property.type === 'boolean' ? 'checked' : 'value'}
                  rules={toolArgumentRules(name, property, selectedToolSchema.required ?? [])}
                >
                  {toolArgumentControl(name, property)}
                </Form.Item>
              ))}
              {Object.keys(selectedToolSchema.properties ?? {}).length === 0 && (
                <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="这个工具不需要参数" />
              )}
            </Form>

            {toolCallResult && (
              <section className={`mcp-tool-result${toolCallResult.error ? ' is-error' : ''}`}>
                <div className="mcp-tool-result-heading">
                  <Space size={8}>
                    <Text strong>调用结果</Text>
                    <Tag color={toolCallResult.error ? 'error' : 'success'}>
                      {toolCallResult.error ? '工具错误' : '成功'}
                    </Tag>
                  </Space>
                  <Text type="secondary">{toolCallResult.durationMs} ms</Text>
                </div>
                <pre>{formatToolCallResult(toolCallResult)}</pre>
              </section>
            )}
          </div>
        )}
      </Modal>
    </main>
  )
}

function formatDateTime(value: string): string {
  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(new Date(value))
}

function parseToolSchema(value: string): ToolInputSchema {
  try {
    return JSON.parse(value) as ToolInputSchema
  } catch {
    return {}
  }
}

function defaultToolArguments(schema: ToolInputSchema): Record<string, unknown> {
  return Object.fromEntries(
    Object.entries(schema.properties ?? {}).flatMap(([name, property]) => {
      if (property.default !== undefined) {
        const value = property.type === 'object' || property.type === 'array'
          ? JSON.stringify(property.default, null, 2)
          : property.default
        return [[name, value]]
      }
      if (property.type === 'boolean') {
        return [[name, false]]
      }
      return []
    }),
  )
}

function normalizeToolArguments(
  values: Record<string, unknown>,
  schema: ToolInputSchema,
): Record<string, unknown> {
  return Object.fromEntries(
    Object.entries(values).flatMap(([name, value]) => {
      if (value === undefined || value === null || value === '') return []
      const property = schema.properties?.[name]
      if ((property?.type === 'object' || property?.type === 'array') && typeof value === 'string') {
        return [[name, JSON.parse(value) as unknown]]
      }
      return [[name, value]]
    }),
  )
}

function toolArgumentRules(
  name: string,
  property: ToolSchemaProperty,
  requiredNames: string[],
): Rule[] {
  const required = requiredNames.includes(name)
  const rules: Rule[] = required
    ? [{ required: true, whitespace: property.type === 'string', message: `请输入 ${property.title || name}` }]
    : []
  if (property.type === 'object' || property.type === 'array') {
    rules.push({
      validator: async (_rule: RuleObject, value: unknown) => {
        if (value === undefined || value === null || value === '') return
        try {
          const parsed = typeof value === 'string' ? JSON.parse(value) : value
          if (property.type === 'array' && !Array.isArray(parsed)) {
            throw new Error('not array')
          }
          if (property.type === 'object' && (Array.isArray(parsed) || typeof parsed !== 'object')) {
            throw new Error('not object')
          }
        } catch {
          throw new Error(property.type === 'array' ? '请输入有效的 JSON 数组' : '请输入有效的 JSON 对象')
        }
      },
    })
  }
  return rules
}

function toolArgumentControl(name: string, property: ToolSchemaProperty) {
  if (property.enum?.length) {
    return (
      <Select
        placeholder={`选择 ${property.title || name}`}
        options={property.enum.map((value) => ({ value, label: String(value) }))}
      />
    )
  }
  if (property.type === 'integer' || property.type === 'number') {
    return (
      <InputNumber
        precision={property.type === 'integer' ? 0 : undefined}
        placeholder={`输入 ${property.title || name}`}
        style={{ width: '100%' }}
      />
    )
  }
  if (property.type === 'boolean') {
    return <Switch checkedChildren="是" unCheckedChildren="否" />
  }
  if (property.type === 'object' || property.type === 'array') {
    return (
      <TextArea
        autoSize={{ minRows: 3, maxRows: 8 }}
        placeholder={property.type === 'array' ? '[ ]' : '{ }'}
      />
    )
  }
  return <Input placeholder={`输入 ${property.title || name}`} />
}

function formatToolCallResult(result: McpToolCallResult): string {
  if (result.structuredContent !== null && result.structuredContent !== undefined) {
    return JSON.stringify(result.structuredContent, null, 2)
  }
  const content = result.content
  if (Array.isArray(content) && content.length === 1) {
    const first = content[0]
    if (first && typeof first === 'object' && 'text' in first && typeof first.text === 'string') {
      try {
        return JSON.stringify(JSON.parse(first.text), null, 2)
      } catch {
        return first.text
      }
    }
  }
  return JSON.stringify(content, null, 2)
}
