import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  App as AntdApp,
  Alert,
  Button,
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
import {
  DeleteOutlined,
  EditOutlined,
  PlusOutlined,
  ReloadOutlined,
  RobotOutlined,
  SearchOutlined,
} from '@ant-design/icons'
import {
  createAgent,
  deleteAgent,
  getAgents,
  updateAgent,
  updateAgentStatus,
  type AgentDetails,
  type AgentInput,
} from '../api/agents'
import { getAvailableModels, type ModelOption } from '../api/models'
import { getKnowledgeBases, type KnowledgeBaseSummary } from '../api/knowledge'
import { getAvailableTools, type ToolDefinitionDetails } from '../api/tools'
import { getSkills, type SkillDetails } from '../api/skills'
import { getMcpServers, type McpServerDetails } from '../api/mcpServers'
import { useAgentWorkspace } from '../contexts/AgentWorkspaceContext'
import { getToolDisplayName } from '../utils/toolLabels'

const { Text, Title } = Typography
const { TextArea } = Input
const DEFAULT_AGENT_SLUG = 'java-learning-assistant'

type StatusFilter = 'ALL' | 'ACTIVE' | 'INACTIVE'

export function AgentManagement({ readOnly = false }: { readOnly?: boolean }) {
  const { message } = AntdApp.useApp()
  const { refreshAgents } = useAgentWorkspace()
  const [form] = Form.useForm<AgentInput>()
  const [agents, setAgents] = useState<AgentDetails[]>([])
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [saving, setSaving] = useState(false)
  const [statusAgentId, setStatusAgentId] = useState<number | null>(null)
  const [deletingAgentId, setDeletingAgentId] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [query, setQuery] = useState('')
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('ALL')
  const [editingAgent, setEditingAgent] = useState<AgentDetails | null>(null)
  const [editorOpen, setEditorOpen] = useState(false)
  const [models, setModels] = useState<ModelOption[]>([])
  const [modelsLoading, setModelsLoading] = useState(false)
  const [modelError, setModelError] = useState<string | null>(null)
  const [knowledgeBases, setKnowledgeBases] = useState<KnowledgeBaseSummary[]>([])
  const [knowledgeBasesLoading, setKnowledgeBasesLoading] = useState(false)
  const [knowledgeBaseError, setKnowledgeBaseError] = useState<string | null>(null)
  const [availableTools, setAvailableTools] = useState<ToolDefinitionDetails[]>([])
  const [toolsLoading, setToolsLoading] = useState(false)
  const [toolError, setToolError] = useState<string | null>(null)
  const [skills, setSkills] = useState<SkillDetails[]>([])
  const [skillsLoading, setSkillsLoading] = useState(false)
  const [skillError, setSkillError] = useState<string | null>(null)
  const [mcpServers, setMcpServers] = useState<McpServerDetails[]>([])
  const [mcpServersLoading, setMcpServersLoading] = useState(false)
  const [mcpServerError, setMcpServerError] = useState<string | null>(null)

  const loadAgents = useCallback(async (refresh = false) => {
    refresh ? setRefreshing(true) : setLoading(true)
    setError(null)
    try {
      setAgents(await getAgents())
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : 'Agent 列表加载失败')
    } finally {
      setLoading(false)
      setRefreshing(false)
    }
  }, [])

  useEffect(() => {
    void loadAgents()
  }, [loadAgents])

  const loadModels = useCallback(async () => {
    setModelsLoading(true)
    setModelError(null)
    try {
      setModels(await getAvailableModels())
    } catch (loadError) {
      setModelError(loadError instanceof Error ? loadError.message : '模型列表加载失败')
    } finally {
      setModelsLoading(false)
    }
  }, [])

  const loadKnowledgeBases = useCallback(async () => {
    setKnowledgeBasesLoading(true)
    setKnowledgeBaseError(null)
    try {
      setKnowledgeBases(await getKnowledgeBases())
    } catch (loadError) {
      setKnowledgeBaseError(loadError instanceof Error ? loadError.message : '知识库列表加载失败')
    } finally {
      setKnowledgeBasesLoading(false)
    }
  }, [])

  const loadAvailableTools = useCallback(async () => {
    setToolsLoading(true)
    setToolError(null)
    try {
      setAvailableTools(await getAvailableTools())
    } catch (loadError) {
      setToolError(loadError instanceof Error ? loadError.message : '工具列表加载失败')
    } finally {
      setToolsLoading(false)
    }
  }, [])

  const loadSkills = useCallback(async () => {
    setSkillsLoading(true)
    setSkillError(null)
    try {
      setSkills(await getSkills())
    } catch (loadError) {
      setSkillError(loadError instanceof Error ? loadError.message : 'Skill 列表加载失败')
    } finally {
      setSkillsLoading(false)
    }
  }, [])

  const loadMcpServers = useCallback(async () => {
    setMcpServersLoading(true)
    setMcpServerError(null)
    try {
      setMcpServers(await getMcpServers())
    } catch (loadError) {
      setMcpServerError(loadError instanceof Error ? loadError.message : 'MCP 服务列表加载失败')
    } finally {
      setMcpServersLoading(false)
    }
  }, [])

  useEffect(() => {
    if (!editorOpen) return
    void loadModels()
    void loadKnowledgeBases()
    void loadAvailableTools()
    void loadSkills()
    void loadMcpServers()
  }, [editorOpen, loadAvailableTools, loadKnowledgeBases, loadMcpServers, loadModels, loadSkills])

  useEffect(() => {
    if (!editorOpen) return
    if (editingAgent) {
      form.setFieldsValue({
        slug: editingAgent.slug,
        name: editingAgent.name,
        description: editingAgent.description ?? '',
        systemPrompt: editingAgent.systemPrompt,
        modelName: editingAgent.modelName,
        ragContextTokenBudget: editingAgent.ragContextTokenBudget,
        knowledgeBaseIds: editingAgent.knowledgeBaseIds,
        toolNames: editingAgent.toolNames,
        mcpServerKeys: editingAgent.mcpServerKeys ?? [],
        skillIds: editingAgent.skillIds ?? [],
        active: editingAgent.active,
      })
      return
    }
    form.resetFields()
    form.setFieldsValue({
      slug: '',
      name: '',
      description: '',
      systemPrompt: '',
      modelName: 'qwen3.7-plus',
      ragContextTokenBudget: 1200,
      knowledgeBaseIds: [],
      toolNames: [],
      mcpServerKeys: [],
      skillIds: [],
      active: true,
    })
  }, [editingAgent, editorOpen, form])

  const filteredAgents = useMemo(() => {
    const normalizedQuery = query.trim().toLowerCase()
    return agents.filter((agent) => {
      const matchesStatus = statusFilter === 'ALL'
        || (statusFilter === 'ACTIVE' ? agent.active : !agent.active)
      const matchesQuery = !normalizedQuery || [agent.name, agent.slug, agent.description, agent.modelName]
        .filter(Boolean)
        .some((value) => value!.toLowerCase().includes(normalizedQuery))
      return matchesStatus && matchesQuery
    })
  }, [agents, query, statusFilter])

  const modelOptions = useMemo(() => {
    const options = models.map((model) => ({
      value: model.id,
      label: `${model.id}  ${model.provider}  ${model.profile}`,
    }))
    const configuredModel = editingAgent?.modelName
    if (configuredModel && !models.some((model) => model.id === configuredModel)) {
      options.unshift({ value: configuredModel, label: `${configuredModel}  当前配置` })
    }
    return options
  }, [editingAgent, models])

  const knowledgeBaseOptions = useMemo(() => knowledgeBases.map((knowledgeBase) => ({
    value: knowledgeBase.id,
    label: knowledgeBase.name,
  })), [knowledgeBases])

  const toolOptions = useMemo(() => availableTools.map((tool) => ({
    value: tool.name,
    label: `${getToolDisplayName(tool.name)}  ${tool.name}`,
  })), [availableTools])

  const skillOptions = useMemo(() => skills.map((skill) => ({
    value: skill.id,
    label: `${skill.name}  ${skill.key}${skill.active ? '' : '  已停用'}`,
  })), [skills])

  const mcpServerOptions = useMemo(() => mcpServers.map((server) => ({
    value: server.key,
    label: `${server.name}  ${server.configured ? '已配置' : '缺少密钥'}${server.enabled ? '' : '  已停用'}`,
    disabled: !server.enabled || !server.configured,
  })), [mcpServers])

  const openCreate = () => {
    setEditingAgent(null)
    setEditorOpen(true)
  }

  const openEdit = (agent: AgentDetails) => {
    setEditingAgent(agent)
    setEditorOpen(true)
  }

  const saveAgent = async () => {
    let values: AgentInput
    try {
      values = await form.validateFields()
    } catch {
      return
    }

    setSaving(true)
    setError(null)
    try {
      const saved = editingAgent
        ? await updateAgent(editingAgent.id, values)
        : await createAgent(values)
      setAgents((current) => editingAgent
        ? current.map((agent) => agent.id === saved.id ? saved : agent)
        : [saved, ...current])
      await refreshAgents()
      setEditorOpen(false)
      void message.success(editingAgent ? 'Agent 已更新' : 'Agent 已创建')
    } catch (saveError) {
      void message.error(saveError instanceof Error ? saveError.message : 'Agent 保存失败')
    } finally {
      setSaving(false)
    }
  }

  const changeStatus = async (agent: AgentDetails, active: boolean) => {
    setStatusAgentId(agent.id)
    try {
      const updated = await updateAgentStatus(agent.id, active)
      setAgents((current) => current.map((item) => item.id === updated.id ? updated : item))
      await refreshAgents()
      void message.success(active ? 'Agent 已启用' : 'Agent 已停用')
    } catch (statusError) {
      void message.error(statusError instanceof Error ? statusError.message : 'Agent 状态更新失败')
    } finally {
      setStatusAgentId(null)
    }
  }

  const removeAgent = async (agent: AgentDetails) => {
    setDeletingAgentId(agent.id)
    try {
      await deleteAgent(agent.id)
      setAgents((current) => current.filter((item) => item.id !== agent.id))
      await refreshAgents()
      void message.success('Agent 已删除')
    } catch (deleteError) {
      void message.error(deleteError instanceof Error ? deleteError.message : 'Agent 删除失败')
    } finally {
      setDeletingAgentId(null)
    }
  }

  const columns: TableColumnsType<AgentDetails> = [
    {
      title: 'Agent',
      key: 'agent',
      width: 330,
      render: (_, agent) => (
        <div className="agent-name-cell">
          <span className="agent-row-icon"><RobotOutlined /></span>
          <div>
            <Space size={7} wrap>
              <Text strong>{agent.name}</Text>
              {agent.slug === DEFAULT_AGENT_SLUG && <Tag color="blue">默认</Tag>}
            </Space>
            <Text type="secondary" code>{agent.slug}</Text>
            {agent.description && <Text type="secondary">{agent.description}</Text>}
          </div>
        </div>
      ),
    },
    {
      title: '模型',
      dataIndex: 'modelName',
      key: 'modelName',
      width: 180,
      render: (modelName: string) => <Tag>{modelName}</Tag>,
    },
    {
      title: '状态',
      key: 'active',
      width: 120,
      render: (_, agent) => (
        <Space size={8}>
          <Switch
            size="small"
            checked={agent.active}
            disabled={readOnly}
            loading={statusAgentId === agent.id}
            aria-label={`${agent.active ? '停用' : '启用'} ${agent.name}`}
            onChange={(checked) => void changeStatus(agent, checked)}
          />
          <Text type={agent.active ? undefined : 'secondary'}>{agent.active ? '启用' : '停用'}</Text>
        </Space>
      ),
    },
    {
      title: '更新时间',
      dataIndex: 'updatedAt',
      key: 'updatedAt',
      width: 180,
      render: (value: string) => <Text type="secondary">{formatDateTime(value)}</Text>,
    },
    {
      title: '操作',
      key: 'actions',
      width: 112,
      fixed: 'right',
      render: (_, agent) => (
        <Space size={2}>
          {!readOnly && (
            <>
          <Tooltip title="编辑 Agent">
            <Button
              type="text"
              icon={<EditOutlined />}
              aria-label={`编辑 ${agent.name}`}
              onClick={() => openEdit(agent)}
            />
          </Tooltip>
          {agent.slug === DEFAULT_AGENT_SLUG ? (
            <Tooltip title="默认 Agent 暂时不能删除">
              <span>
                <Button type="text" danger disabled icon={<DeleteOutlined />} aria-label="默认 Agent 不能删除" />
              </span>
            </Tooltip>
          ) : (
            <Popconfirm
              title={`删除 ${agent.name}？`}
              description="删除后无法恢复。有关联数据时系统会拒绝操作。"
              okText="删除"
              cancelText="取消"
              okButtonProps={{ danger: true, loading: deletingAgentId === agent.id }}
              onConfirm={() => removeAgent(agent)}
            >
              <Tooltip title="删除 Agent">
                <Button
                  type="text"
                  danger
                  icon={<DeleteOutlined />}
                  aria-label={`删除 ${agent.name}`}
                />
              </Tooltip>
            </Popconfirm>
          )}
            </>
          )}
        </Space>
      ),
    },
  ]

  return (
    <main className="agent-management">
      <header className="agent-page-header">
        <div>
          <Text type="secondary">配置目录</Text>
          <Title level={2}>Agent 管理</Title>
        </div>
        <Space>
          <Tooltip title="刷新 Agent">
            <Button
              icon={<ReloadOutlined spin={refreshing} />}
              loading={refreshing}
              aria-label="刷新 Agent"
              onClick={() => void loadAgents(true)}
            />
          </Tooltip>
          {!readOnly && <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>创建 Agent</Button>}
        </Space>
      </header>

      <section className="agent-management-content">
        {error && (
          <Alert
            className="agent-alert"
            type="error"
            showIcon
            title={error}
            action={<Button size="small" danger onClick={() => void loadAgents()}>重新加载</Button>}
          />
        )}

        <div className="agent-toolbar">
          <Input
            allowClear
            prefix={<SearchOutlined />}
            placeholder="搜索名称、标识或模型"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
          <Segmented<StatusFilter>
            value={statusFilter}
            options={[
              { value: 'ALL', label: `全部 ${agents.length}` },
              { value: 'ACTIVE', label: `启用 ${agents.filter((agent) => agent.active).length}` },
              { value: 'INACTIVE', label: `停用 ${agents.filter((agent) => !agent.active).length}` },
            ]}
            onChange={setStatusFilter}
          />
        </div>

        <div className="agent-table-shell">
          {loading ? (
            <div className="agent-loading"><Spin size="large" /><Text type="secondary">正在读取 Agent</Text></div>
          ) : (
            <Table<AgentDetails>
              rowKey="id"
              columns={readOnly ? columns.filter((column) => column.key !== 'actions') : columns}
              dataSource={filteredAgents}
              pagination={{ pageSize: 10, hideOnSinglePage: true }}
              scroll={{ x: 940 }}
              locale={{
                emptyText: (
                  <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="没有符合条件的 Agent">
                    {!readOnly && !query && statusFilter === 'ALL' && (
                      <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>创建 Agent</Button>
                    )}
                  </Empty>
                ),
              }}
            />
          )}
        </div>
      </section>

      <Modal
        className="agent-editor-modal"
        open={editorOpen}
        title={editingAgent ? '编辑 Agent' : '创建 Agent'}
        okText={editingAgent ? '保存更改' : '创建 Agent'}
        cancelText="取消"
        confirmLoading={saving}
        width={720}
        destroyOnHidden
        onOk={() => void saveAgent()}
        onCancel={() => setEditorOpen(false)}
      >
        <Form<AgentInput> form={form} layout="vertical" requiredMark={false}>
          <div className="agent-form-grid">
            <Form.Item
              label="名称"
              name="name"
              rules={[{ required: true, whitespace: true, message: '请输入 Agent 名称' }, { max: 120 }]}
            >
              <Input placeholder="例如：Spring 代码审查助手" />
            </Form.Item>
            <Form.Item
              label="唯一标识"
              name="slug"
              extra="小写字母、数字和连字符，创建后仍可修改"
              rules={[
                { required: true, whitespace: true, message: '请输入 Agent 标识' },
                { min: 3, max: 100 },
                { pattern: /^[a-z0-9]+(?:-[a-z0-9]+)*$/, message: '只能包含小写字母、数字和单个连字符' },
              ]}
            >
              <Input placeholder="spring-reviewer" />
            </Form.Item>
          </div>

          <Form.Item label="说明" name="description" rules={[{ max: 500 }]}>
            <Input placeholder="简要说明这个 Agent 的职责" />
          </Form.Item>

          <div className="agent-form-grid agent-form-grid-compact">
            <Form.Item
              label="模型"
              name="modelName"
              validateStatus={modelError ? 'error' : undefined}
              help={modelError}
              rules={[{ required: true, message: '请选择模型' }]}
            >
              <Select
                showSearch
                loading={modelsLoading}
                optionFilterProp="label"
                placeholder="选择模型"
                options={modelOptions}
                notFoundContent={modelsLoading ? <Spin size="small" /> : '没有可用模型'}
              />
            </Form.Item>
            <Form.Item label="状态" name="active" valuePropName="checked">
              <Switch checkedChildren="启用" unCheckedChildren="停用" />
            </Form.Item>
          </div>

          <div className="agent-form-grid agent-form-grid-compact">
            <Form.Item
              label="知识库"
              name="knowledgeBaseIds"
              validateStatus={knowledgeBaseError ? 'error' : undefined}
              help={knowledgeBaseError}
            >
              <Select
                mode="multiple"
                allowClear
                loading={knowledgeBasesLoading}
                optionFilterProp="label"
                placeholder="选择知识库"
                options={knowledgeBaseOptions}
                maxTagCount="responsive"
                notFoundContent={knowledgeBasesLoading ? <Spin size="small" /> : '没有可用知识库'}
              />
            </Form.Item>
            <Form.Item
              label="RAG 上下文预算"
              name="ragContextTokenBudget"
              rules={[
                { required: true, message: '请输入上下文预算' },
                { type: 'number', min: 200, max: 8000, message: '请输入 200 到 8000' },
              ]}
            >
              <InputNumber
                min={200}
                max={8000}
                step={100}
                style={{ width: '100%' }}
              />
            </Form.Item>
          </div>

          <Form.Item
            label="Skill"
            name="skillIds"
            validateStatus={skillError ? 'error' : undefined}
            help={skillError}
          >
            <Select
              mode="multiple"
              allowClear
              loading={skillsLoading}
              optionFilterProp="label"
              placeholder="选择 Skill"
              options={skillOptions}
              maxTagCount="responsive"
              notFoundContent={skillsLoading ? <Spin size="small" /> : '没有可用 Skill'}
            />
          </Form.Item>

          <Form.Item
            label="工具"
            name="toolNames"
            validateStatus={toolError ? 'error' : undefined}
            help={toolError}
          >
            <Select
              mode="multiple"
              allowClear
              loading={toolsLoading}
              optionFilterProp="label"
              placeholder="选择工具"
              options={toolOptions}
              maxTagCount="responsive"
              notFoundContent={toolsLoading ? <Spin size="small" /> : '没有可用工具'}
            />
          </Form.Item>

          <Form.Item
            label="MCP 服务"
            name="mcpServerKeys"
            validateStatus={mcpServerError ? 'error' : undefined}
            help={mcpServerError}
          >
            <Select
              mode="multiple"
              allowClear
              loading={mcpServersLoading}
              optionFilterProp="label"
              placeholder="选择 MCP 服务"
              options={mcpServerOptions}
              maxTagCount="responsive"
              notFoundContent={mcpServersLoading ? <Spin size="small" /> : '没有可用 MCP 服务'}
            />
          </Form.Item>

          <Form.Item
            label="系统提示词"
            name="systemPrompt"
            rules={[
              { required: true, whitespace: true, message: '请输入系统提示词' },
              { max: 20000, message: '系统提示词不能超过 20000 个字符' },
            ]}
          >
            <TextArea
              rows={8}
              showCount
              maxLength={20000}
              placeholder="定义 Agent 的角色、边界和回答方式"
            />
          </Form.Item>
        </Form>
      </Modal>
    </main>
  )
}

function formatDateTime(value: string): string {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(date)
}
