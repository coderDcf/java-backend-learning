import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  App as AntdApp,
  Alert,
  Button,
  Drawer,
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
  BookOutlined,
  DeleteOutlined,
  EditOutlined,
  HistoryOutlined,
  PlusOutlined,
  ReloadOutlined,
  SearchOutlined,
} from '@ant-design/icons'
import {
  createSkill,
  deleteSkill,
  getSkills,
  getSkillInvocations,
  updateSkill,
  updateSkillStatus,
  type SkillDetails,
  type SkillInput,
  type SkillInvocationDetails,
} from '../api/skills'
import { getAvailableTools, type ToolDefinitionDetails } from '../api/tools'
import { getMcpServers, type McpServerDetails } from '../api/mcpServers'

const { Text, Title } = Typography
const { TextArea } = Input
type StatusFilter = 'ALL' | 'ACTIVE' | 'INACTIVE'

export function SkillManagement({ readOnly = false }: { readOnly?: boolean }) {
  const { message } = AntdApp.useApp()
  const [form] = Form.useForm<SkillInput>()
  const [skills, setSkills] = useState<SkillDetails[]>([])
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [saving, setSaving] = useState(false)
  const [statusSkillId, setStatusSkillId] = useState<number | null>(null)
  const [deletingSkillId, setDeletingSkillId] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [query, setQuery] = useState('')
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('ALL')
  const [editingSkill, setEditingSkill] = useState<SkillDetails | null>(null)
  const [editorOpen, setEditorOpen] = useState(false)
  const [invocationDrawerOpen, setInvocationDrawerOpen] = useState(false)
  const [invocationSkill, setInvocationSkill] = useState<SkillDetails | null>(null)
  const [invocations, setInvocations] = useState<SkillInvocationDetails[]>([])
  const [invocationsLoading, setInvocationsLoading] = useState(false)
  const [invocationError, setInvocationError] = useState<string | null>(null)
  const [availableTools, setAvailableTools] = useState<ToolDefinitionDetails[]>([])
  const [availableMcpServers, setAvailableMcpServers] = useState<McpServerDetails[]>([])
  const [dependenciesLoading, setDependenciesLoading] = useState(false)

  const loadSkills = useCallback(async (refresh = false) => {
    refresh ? setRefreshing(true) : setLoading(true)
    setError(null)
    try {
      setSkills(await getSkills())
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : 'Skill 列表加载失败')
    } finally {
      setLoading(false)
      setRefreshing(false)
    }
  }, [])

  useEffect(() => {
    void loadSkills()
  }, [loadSkills])

  useEffect(() => {
    if (!editorOpen) return
    if (editingSkill) {
      form.setFieldsValue({
        key: editingSkill.key,
        name: editingSkill.name,
        description: editingSkill.description,
        instructions: editingSkill.instructions,
        priority: editingSkill.priority,
        intentExamples: editingSkill.intentExamples,
        requiredToolNames: editingSkill.requiredToolNames,
        requiredMcpServerKeys: editingSkill.requiredMcpServerKeys,
        active: editingSkill.active,
      })
      return
    }
    form.resetFields()
    form.setFieldsValue({
      key: '',
      name: '',
      description: '',
      instructions: '',
      priority: 100,
      intentExamples: [],
      requiredToolNames: [],
      requiredMcpServerKeys: [],
      active: true,
    })
  }, [editingSkill, editorOpen, form])

  useEffect(() => {
    if (!editorOpen) return
    setDependenciesLoading(true)
    Promise.all([getAvailableTools(), getMcpServers()])
      .then(([tools, mcpServers]) => {
        setAvailableTools(tools)
        setAvailableMcpServers(mcpServers)
      })
      .catch((loadError: unknown) => {
        void message.error(loadError instanceof Error ? loadError.message : 'Skill 依赖选项加载失败')
      })
      .finally(() => setDependenciesLoading(false))
  }, [editorOpen, message])

  const filteredSkills = useMemo(() => {
    const normalizedQuery = query.trim().toLowerCase()
    return skills.filter((skill) => {
      const matchesStatus = statusFilter === 'ALL'
        || (statusFilter === 'ACTIVE' ? skill.active : !skill.active)
      const matchesQuery = !normalizedQuery
        || [skill.name, skill.key, skill.description]
          .some((value) => value.toLowerCase().includes(normalizedQuery))
      return matchesStatus && matchesQuery
    })
  }, [query, skills, statusFilter])

  const openCreate = () => {
    setEditingSkill(null)
    setEditorOpen(true)
  }

  const openEdit = (skill: SkillDetails) => {
    setEditingSkill(skill)
    setEditorOpen(true)
  }

  const saveSkill = async () => {
    let values: SkillInput
    try {
      values = await form.validateFields()
    } catch {
      return
    }

    setSaving(true)
    try {
      const saved = editingSkill
        ? await updateSkill(editingSkill.id, values)
        : await createSkill(values)
      setSkills((current) => editingSkill
        ? current.map((skill) => skill.id === saved.id ? saved : skill)
        : [saved, ...current])
      setEditorOpen(false)
      void message.success(editingSkill ? 'Skill 已更新' : 'Skill 已创建')
    } catch (saveError) {
      void message.error(saveError instanceof Error ? saveError.message : 'Skill 保存失败')
    } finally {
      setSaving(false)
    }
  }

  const changeStatus = async (skill: SkillDetails, active: boolean) => {
    setStatusSkillId(skill.id)
    try {
      const updated = await updateSkillStatus(skill.id, active)
      setSkills((current) => current.map((item) => item.id === updated.id ? updated : item))
      void message.success(active ? 'Skill 已启用' : 'Skill 已停用')
    } catch (statusError) {
      void message.error(statusError instanceof Error ? statusError.message : 'Skill 状态更新失败')
    } finally {
      setStatusSkillId(null)
    }
  }

  const removeSkill = async (skill: SkillDetails) => {
    setDeletingSkillId(skill.id)
    try {
      await deleteSkill(skill.id)
      setSkills((current) => current.filter((item) => item.id !== skill.id))
      void message.success('Skill 已删除')
    } catch (deleteError) {
      void message.error(deleteError instanceof Error ? deleteError.message : 'Skill 删除失败')
    } finally {
      setDeletingSkillId(null)
    }
  }

  const openInvocations = async (skill: SkillDetails) => {
    setInvocationSkill(skill)
    setInvocationDrawerOpen(true)
    setInvocations([])
    setInvocationError(null)
    setInvocationsLoading(true)
    try {
      setInvocations(await getSkillInvocations(skill.id))
    } catch (loadError) {
      setInvocationError(loadError instanceof Error ? loadError.message : '调用记录加载失败')
    } finally {
      setInvocationsLoading(false)
    }
  }

  const columns: TableColumnsType<SkillDetails> = [
    {
      title: 'Skill',
      key: 'skill',
      width: 360,
      render: (_, skill) => (
        <div className="skill-name-cell">
          <span className="skill-row-icon"><BookOutlined /></span>
          <div>
            <Text strong>{skill.name}</Text>
            <Text type="secondary" code>{skill.key}</Text>
            <Text type="secondary">{skill.description}</Text>
          </div>
        </div>
      ),
    },
    {
      title: '优先级',
      dataIndex: 'priority',
      key: 'priority',
      width: 100,
      render: (priority: number) => <Tag>{priority}</Tag>,
    },
    {
      title: '已绑定',
      dataIndex: 'agentCount',
      key: 'agentCount',
      width: 100,
      render: (agentCount: number) => <Text>{agentCount} 个 Agent</Text>,
    },
    {
      title: '调用',
      key: 'invocations',
      width: 150,
      render: (_, skill) => (
        <div className="skill-invocation-summary">
          <Text>{skill.invocationCount} 次</Text>
          <Text type="secondary">
            {skill.lastInvokedAt ? formatDateTime(skill.lastInvokedAt) : '暂无调用'}
          </Text>
        </div>
      ),
    },
    {
      title: '状态',
      key: 'active',
      width: 120,
      render: (_, skill) => (
        <Space size={8}>
          <Switch
            size="small"
            checked={skill.active}
            disabled={readOnly}
            loading={statusSkillId === skill.id}
            aria-label={`${skill.active ? '停用' : '启用'} ${skill.name}`}
            onChange={(checked) => void changeStatus(skill, checked)}
          />
          <Text type={skill.active ? undefined : 'secondary'}>{skill.active ? '启用' : '停用'}</Text>
        </Space>
      ),
    },
    {
      title: '操作',
      key: 'actions',
      width: 112,
      fixed: 'right',
      render: (_, skill) => (
        <Space size={2}>
          <Tooltip title="查看调用记录">
            <Button
              type="text"
              icon={<HistoryOutlined />}
              aria-label={`查看 ${skill.name} 调用记录`}
              onClick={() => void openInvocations(skill)}
            />
          </Tooltip>
          {!readOnly && <Tooltip title="编辑 Skill">
            <Button
              type="text"
              icon={<EditOutlined />}
              aria-label={`编辑 ${skill.name}`}
              onClick={() => openEdit(skill)}
            />
          </Tooltip>}
          {!readOnly && <Popconfirm
            title={`删除 ${skill.name}？`}
            description={skill.agentCount > 0
              ? '请先从所有 Agent 中解除绑定。'
              : skill.invocationCount > 0 ? '已有调用历史，不能删除。' : '删除后无法恢复。'}
            okText="删除"
            cancelText="取消"
            okButtonProps={{ danger: true, loading: deletingSkillId === skill.id }}
            onConfirm={() => removeSkill(skill)}
          >
            <Tooltip title={skill.agentCount > 0
              ? '已绑定 Agent，不能删除'
              : skill.invocationCount > 0 ? '已有调用记录，不能删除' : '删除 Skill'}>
              <span>
                <Button
                  type="text"
                  danger
                  disabled={skill.agentCount > 0 || skill.invocationCount > 0}
                  icon={<DeleteOutlined />}
                  aria-label={`删除 ${skill.name}`}
                />
              </span>
            </Tooltip>
          </Popconfirm>}
        </Space>
      ),
    },
  ]

  return (
    <main className="skill-management">
      <header className="skill-page-header">
        <div>
          <Text type="secondary">行为能力</Text>
          <Title level={2}>Skill 管理</Title>
        </div>
        <Space>
          <Tooltip title="刷新 Skill">
            <Button
              icon={<ReloadOutlined spin={refreshing} />}
              loading={refreshing}
              aria-label="刷新 Skill"
              onClick={() => void loadSkills(true)}
            />
          </Tooltip>
          {!readOnly && <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>创建 Skill</Button>}
        </Space>
      </header>

      <section className="skill-management-content">
        {error && (
          <Alert
            className="skill-alert"
            type="error"
            showIcon
            title={error}
            action={<Button size="small" danger onClick={() => void loadSkills()}>重新加载</Button>}
          />
        )}

        <div className="skill-toolbar">
          <Input
            allowClear
            prefix={<SearchOutlined />}
            placeholder="搜索名称、标识或说明"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
          <Segmented<StatusFilter>
            value={statusFilter}
            options={[
              { value: 'ALL', label: `全部 ${skills.length}` },
              { value: 'ACTIVE', label: `启用 ${skills.filter((skill) => skill.active).length}` },
              { value: 'INACTIVE', label: `停用 ${skills.filter((skill) => !skill.active).length}` },
            ]}
            onChange={setStatusFilter}
          />
        </div>

        <div className="skill-table-shell">
          {loading ? (
            <div className="skill-loading"><Spin size="large" /><Text type="secondary">正在读取 Skill</Text></div>
          ) : (
            <Table<SkillDetails>
              rowKey="id"
              columns={columns}
              dataSource={filteredSkills}
              pagination={{ pageSize: 10, hideOnSinglePage: true }}
              scroll={{ x: 1010 }}
              locale={{
                emptyText: (
                  <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="没有符合条件的 Skill">
                    {!readOnly && !query && statusFilter === 'ALL' && (
                      <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>创建 Skill</Button>
                    )}
                  </Empty>
                ),
              }}
            />
          )}
        </div>
      </section>

      <Modal
        className="skill-editor-modal"
        open={editorOpen}
        title={editingSkill ? '编辑 Skill' : '创建 Skill'}
        okText={editingSkill ? '保存更改' : '创建 Skill'}
        cancelText="取消"
        confirmLoading={saving}
        width={680}
        destroyOnHidden
        onOk={() => void saveSkill()}
        onCancel={() => setEditorOpen(false)}
      >
        <Form<SkillInput> form={form} layout="vertical" requiredMark={false}>
          <div className="skill-form-grid">
            <Form.Item
              label="名称"
              name="name"
              rules={[{ required: true, whitespace: true, message: '请输入 Skill 名称' }, { max: 160 }]}
            >
              <Input placeholder="例如：代码审查" />
            </Form.Item>
            <Form.Item
              label="唯一标识"
              name="key"
              rules={[
                { required: true, whitespace: true, message: '请输入 Skill 标识' },
                { min: 3, max: 100 },
                { pattern: /^[a-z0-9]+(?:-[a-z0-9]+)*$/, message: '只能包含小写字母、数字和单个连字符' },
              ]}
            >
              <Input placeholder="code-review" />
            </Form.Item>
          </div>

          <Form.Item
            label="说明"
            name="description"
            rules={[{ required: true, whitespace: true, message: '请输入 Skill 说明' }, { max: 500 }]}
          >
            <Input placeholder="说明这个 Skill 适合处理什么任务" />
          </Form.Item>

          <Form.Item
            label="意图示例"
            name="intentExamples"
            extra="输入用户可能提出的典型请求，回车添加"
          >
            <Select
              mode="tags"
              maxCount={20}
              tokenSeparators={['\n']}
              placeholder="例如：帮我审查这段代码"
              options={[]}
            />
          </Form.Item>

          <div className="skill-form-grid">
            <Form.Item label="必需工具" name="requiredToolNames">
              <Select
                mode="multiple"
                allowClear
                loading={dependenciesLoading}
                placeholder="选择激活该 Skill 所需的工具"
                options={availableTools.map((tool) => ({
                  value: tool.name,
                  label: tool.name,
                }))}
              />
            </Form.Item>
            <Form.Item label="必需 MCP 服务" name="requiredMcpServerKeys">
              <Select
                mode="multiple"
                allowClear
                loading={dependenciesLoading}
                placeholder="选择激活该 Skill 所需的 MCP"
                options={availableMcpServers.map((server) => ({
                  value: server.key,
                  label: `${server.name} (${server.key})`,
                  disabled: !server.enabled,
                }))}
              />
            </Form.Item>
          </div>

          <div className="skill-form-grid skill-form-grid-compact">
            <Form.Item
              label="优先级"
              name="priority"
              extra="数值越小越先向模型展示"
              rules={[{ required: true, message: '请输入优先级' }]}
            >
              <InputNumber min={0} max={1000} precision={0} />
            </Form.Item>
            <Form.Item label="状态" name="active" valuePropName="checked">
              <Switch checkedChildren="启用" unCheckedChildren="停用" />
            </Form.Item>
          </div>

          <Form.Item
            label="执行指令"
            name="instructions"
            rules={[
              { required: true, whitespace: true, message: '请输入 Skill 指令' },
              { max: 20000, message: 'Skill 指令不能超过 20000 个字符' },
            ]}
          >
            <TextArea
              rows={10}
              showCount
              maxLength={20000}
              placeholder="定义执行步骤、约束和输出要求"
            />
          </Form.Item>
        </Form>
      </Modal>

      <Drawer
        className="skill-invocation-drawer"
        title={invocationSkill ? `${invocationSkill.name} 调用记录` : 'Skill 调用记录'}
        placement="right"
        size="min(860px, 96vw)"
        open={invocationDrawerOpen}
        onClose={() => setInvocationDrawerOpen(false)}
        extra={<Tag>{invocationSkill?.invocationCount ?? 0} 次</Tag>}
      >
        {invocationError && (
          <Alert type="error" showIcon title={invocationError} className="skill-invocation-alert" />
        )}
        <Table<SkillInvocationDetails>
          rowKey="id"
          loading={invocationsLoading}
          dataSource={invocations}
          pagination={{ pageSize: 20, hideOnSinglePage: true }}
          scroll={{ x: 780 }}
          locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="暂无调用记录" /> }}
          columns={[
            {
              title: '状态',
              dataIndex: 'status',
              key: 'status',
              width: 100,
              render: (status: SkillInvocationDetails['status']) => (
                <Tag color={invocationStatusColor(status)}>{invocationStatusLabel(status)}</Tag>
              ),
            },
            {
              title: 'Agent / 模型',
              key: 'agent',
              width: 190,
              render: (_, invocation) => (
                <div className="skill-invocation-agent">
                  <Text strong>{invocation.agentName}</Text>
                  <Text type="secondary">{invocation.modelName}</Text>
                </div>
              ),
            },
            {
              title: '任务',
              key: 'task',
              width: 220,
              render: (_, invocation) => (
                <div className="skill-invocation-task">
                  <Text code>{invocation.taskId}</Text>
                  <Text type="secondary">会话 {invocation.sessionId}</Text>
                  {invocation.activationReason && (
                    <Text type="secondary">触发原因：{invocation.activationReason}</Text>
                  )}
                  {invocation.errorMessage && <Text type="danger">{invocation.errorMessage}</Text>}
                </div>
              ),
            },
            {
              title: '耗时',
              dataIndex: 'durationMs',
              key: 'durationMs',
              width: 90,
              render: (durationMs: number | null) => durationMs === null ? '-' : `${durationMs} ms`,
            },
            {
              title: '开始时间',
              dataIndex: 'startedAt',
              key: 'startedAt',
              width: 150,
              render: (startedAt: string) => <Text type="secondary">{formatDateTime(startedAt)}</Text>,
            },
          ]}
        />
      </Drawer>
    </main>
  )
}

function formatDateTime(value: string): string {
  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  }).format(new Date(value))
}

function invocationStatusLabel(status: SkillInvocationDetails['status']): string {
  return ({
    RUNNING: '执行中',
    SUCCESS: '成功',
    FAILED: '失败',
    CANCELLED: '已终止',
  })[status]
}

function invocationStatusColor(status: SkillInvocationDetails['status']): string {
  return ({
    RUNNING: 'processing',
    SUCCESS: 'success',
    FAILED: 'error',
    CANCELLED: 'default',
  })[status]
}
