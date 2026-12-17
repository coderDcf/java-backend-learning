import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  App as AntdApp,
  Alert,
  Button,
  Card,
  Col,
  Empty,
  Flex,
  Input,
  Layout,
  Menu,
  Progress,
  Row,
  Segmented,
  Select,
  Space,
  Spin,
  Statistic,
  Table,
  Tag,
  Tooltip,
  Typography,
  type TableColumnsType,
} from 'antd'
import {
  CheckCircleOutlined,
  ClockCircleOutlined,
  CloseCircleOutlined,
  DashboardOutlined,
  DeleteOutlined,
  EditOutlined,
  FileDoneOutlined,
  InboxOutlined,
  PlusOutlined,
  ReloadOutlined,
  SearchOutlined,
} from '@ant-design/icons'
import { createTask, deleteTask, getTasks, updateTask, updateTaskStatus } from './api/tasks'
import { DeleteDialog } from './components/DeleteDialog'
import { TaskDialog } from './components/TaskDialog'
import type { Task, TaskPayload, TaskStatus } from './types/task'

const { Content, Header, Sider } = Layout
const { Text, Title } = Typography

type FilterKey = 'ALL' | TaskStatus
type DialogState = { type: 'create' } | { type: 'edit'; task: Task } | { type: 'delete'; task: Task } | null

const STATUS_META: Record<TaskStatus, { label: string; icon: React.ReactNode }> = {
  TODO: { label: '待办', icon: <InboxOutlined /> },
  IN_PROGRESS: { label: '进行中', icon: <ClockCircleOutlined /> },
  DONE: { label: '已完成', icon: <CheckCircleOutlined /> },
  CANCELLED: { label: '已取消', icon: <CloseCircleOutlined /> },
}

const STATUS_TRANSITIONS: Record<TaskStatus, TaskStatus[]> = {
  TODO: ['TODO', 'IN_PROGRESS', 'CANCELLED'],
  IN_PROGRESS: ['IN_PROGRESS', 'DONE', 'CANCELLED'],
  DONE: ['DONE', 'TODO'],
  CANCELLED: ['CANCELLED'],
}

const FILTERS: Array<{ key: FilterKey; label: string; icon: React.ReactNode }> = [
  { key: 'ALL', label: '全部任务', icon: <DashboardOutlined /> },
  { key: 'TODO', label: '待办', icon: <InboxOutlined /> },
  { key: 'IN_PROGRESS', label: '进行中', icon: <ClockCircleOutlined /> },
  { key: 'DONE', label: '已完成', icon: <CheckCircleOutlined /> },
  { key: 'CANCELLED', label: '已取消', icon: <CloseCircleOutlined /> },
]

const PRIORITY_META = {
  LOW: { label: '低', color: 'blue' },
  MEDIUM: { label: '中', color: 'default' },
  HIGH: { label: '高', color: 'error' },
} as const

function formatDate(value: string): string {
  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(new Date(value))
}

function getErrorMessage(error: unknown): string {
  return error instanceof Error ? error.message : '操作失败，请稍后重试'
}

export default function App() {
  const { message } = AntdApp.useApp()
  const [tasks, setTasks] = useState<Task[]>([])
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [pageError, setPageError] = useState<string | null>(null)
  const [actionError, setActionError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [updatingTaskIds, setUpdatingTaskIds] = useState<Set<number>>(() => new Set())
  const [dialog, setDialog] = useState<DialogState>(null)
  const [activeFilter, setActiveFilter] = useState<FilterKey>('ALL')
  const [searchQuery, setSearchQuery] = useState('')

  const loadTasks = useCallback(async (quiet = false) => {
    quiet ? setRefreshing(true) : setLoading(true)
    setPageError(null)

    try {
      setTasks(await getTasks())
    } catch (error) {
      setPageError(getErrorMessage(error))
    } finally {
      setLoading(false)
      setRefreshing(false)
    }
  }, [])

  useEffect(() => {
    void loadTasks()
  }, [loadTasks])

  const counts = useMemo(() => {
    const byStatus: Record<TaskStatus, number> = { TODO: 0, IN_PROGRESS: 0, DONE: 0, CANCELLED: 0 }
    tasks.forEach((task) => { byStatus[task.status] += 1 })
    return byStatus
  }, [tasks])

  const filteredTasks = useMemo(() => {
    const query = searchQuery.trim().toLocaleLowerCase('zh-CN')
    return tasks
      .filter((task) => activeFilter === 'ALL' || task.status === activeFilter)
      .filter((task) => !query || `${task.title} ${task.description}`.toLocaleLowerCase('zh-CN').includes(query))
      .sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt))
  }, [activeFilter, searchQuery, tasks])

  const completionRate = tasks.length ? Math.round((counts.DONE / tasks.length) * 100) : 0

  const closeDialog = () => {
    if (busy) return
    setDialog(null)
    setActionError(null)
  }

  const openDialog = (nextDialog: Exclude<DialogState, null>) => {
    setActionError(null)
    setDialog(nextDialog)
  }

  const handleCreate = async (payload: TaskPayload) => {
    setBusy(true)
    setActionError(null)
    try {
      const task = await createTask(payload)
      setTasks((current) => [...current, task])
      setDialog(null)
      message.success('任务已创建')
    } catch (error) {
      setActionError(getErrorMessage(error))
    } finally {
      setBusy(false)
    }
  }

  const handleUpdate = async (task: Task, payload: TaskPayload) => {
    setBusy(true)
    setActionError(null)
    try {
      await updateTask(task.id, payload)
      setTasks((current) => current.map((item) => item.id === task.id ? { ...item, ...payload } : item))
      setDialog(null)
      message.success('修改已保存')
    } catch (error) {
      setActionError(getErrorMessage(error))
    } finally {
      setBusy(false)
    }
  }

  const handleDelete = async (task: Task) => {
    setBusy(true)
    setActionError(null)
    try {
      await deleteTask(task.id)
      setTasks((current) => current.filter((item) => item.id !== task.id))
      setDialog(null)
      message.success('任务已删除')
    } catch (error) {
      setActionError(getErrorMessage(error))
    } finally {
      setBusy(false)
    }
  }

  const handleStatusChange = async (task: Task, status: TaskStatus) => {
    if (status === task.status) return

    setUpdatingTaskIds((current) => new Set(current).add(task.id))
    try {
      const updatedTask = await updateTaskStatus(task.id, status)
      setTasks((current) => current.map((item) => item.id === task.id ? updatedTask : item))
      message.success(`任务已设为${STATUS_META[updatedTask.status].label}`)
    } catch (error) {
      message.error(getErrorMessage(error))
    } finally {
      setUpdatingTaskIds((current) => {
        const next = new Set(current)
        next.delete(task.id)
        return next
      })
    }
  }

  const columns = useMemo<TableColumnsType<Task>>(() => [
    {
      title: '任务',
      dataIndex: 'title',
      key: 'title',
      render: (_, task) => (
        <Flex vertical gap={2} className="task-cell">
          <Space size={8}>
            <Text type="secondary" className="task-id">#{task.id}</Text>
            <Text strong ellipsis={{ tooltip: task.title }}>{task.title}</Text>
          </Space>
          <Text type="secondary" ellipsis={{ tooltip: task.description || '暂无任务说明' }}>
            {task.description || '暂无任务说明'}
          </Text>
        </Flex>
      ),
    },
    {
      title: '状态',
      dataIndex: 'status',
      key: 'status',
      width: 150,
      render: (status: TaskStatus, task) => status === 'CANCELLED' ? (
        <Tag icon={STATUS_META[status].icon}>{STATUS_META[status].label}</Tag>
      ) : (
        <Select<TaskStatus>
          value={status}
          loading={updatingTaskIds.has(task.id)}
          disabled={updatingTaskIds.has(task.id)}
          aria-label={`更改“${task.title}”的状态`}
          options={STATUS_TRANSITIONS[status].map((nextStatus) => ({
            value: nextStatus,
            label: STATUS_META[nextStatus].label,
          }))}
          onChange={(nextStatus) => void handleStatusChange(task, nextStatus)}
        />
      ),
    },
    {
      title: '优先级',
      dataIndex: 'priority',
      key: 'priority',
      width: 92,
      render: (priority: Task['priority']) => (
        <Tag color={PRIORITY_META[priority].color}>{PRIORITY_META[priority].label}</Tag>
      ),
    },
    {
      title: '创建时间',
      dataIndex: 'createdAt',
      key: 'createdAt',
      width: 132,
      render: (createdAt: string) => <Text type="secondary">{formatDate(createdAt)}</Text>,
    },
    {
      title: '操作',
      key: 'actions',
      width: 96,
      align: 'right',
      render: (_, task) => (
        <Space size={2}>
          <Tooltip title="编辑任务">
            <Button type="text" icon={<EditOutlined />} aria-label={`编辑 ${task.title}`} onClick={() => openDialog({ type: 'edit', task })} />
          </Tooltip>
          <Tooltip title="删除任务">
            <Button danger type="text" icon={<DeleteOutlined />} aria-label={`删除 ${task.title}`} onClick={() => openDialog({ type: 'delete', task })} />
          </Tooltip>
        </Space>
      ),
    },
  ], [updatingTaskIds])

  const activeFilterLabel = FILTERS.find((item) => item.key === activeFilter)?.label ?? '全部任务'
  const emptyDescription = searchQuery
    ? '没有匹配的任务'
    : activeFilter === 'ALL' ? '清单还是空的' : `暂无${activeFilterLabel}任务`

  return (
    <Layout className="app-layout">
      <Sider className="app-sider" width={240} theme="dark">
        <div className="brand">
          <span className="brand-mark"><CheckCircleOutlined /></span>
          <span>Taskflow</span>
        </div>

        <Text className="nav-label">工作区</Text>
        <Menu
          theme="dark"
          mode="inline"
          selectedKeys={['my-tasks']}
          items={[
            {
              key: 'my-tasks',
              icon: <FileDoneOutlined />,
              label: '我的任务',
              extra: tasks.length,
            },
          ]}
        />

        <div className="sidebar-summary">
          <Flex justify="space-between" align="center">
            <Text>完成进度</Text>
            <Text strong>{completionRate}%</Text>
          </Flex>
          <Progress percent={completionRate} showInfo={false} size="small" />
          <Text type="secondary">{counts.DONE} 个已完成，{counts.TODO + counts.IN_PROGRESS} 个待推进</Text>
        </div>
      </Sider>

      <Layout className="main-layout">
        <Header className="page-header">
          <div>
            <Text type="secondary">
              {new Intl.DateTimeFormat('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' }).format(new Date())}
            </Text>
            <Title level={2}>任务工作台</Title>
          </div>
          <Button
            className="new-task-button"
            type="primary"
            size="large"
            icon={<PlusOutlined />}
            onClick={() => openDialog({ type: 'create' })}
          >
            <span className="button-label">新建任务</span>
          </Button>
        </Header>

        <Content className="page-content">
          <Row gutter={[16, 16]} className="metrics-row">
            <Col xs={12} lg={6}>
              <Card><Statistic title="全部任务" value={tasks.length} prefix={<FileDoneOutlined />} /></Card>
            </Col>
            <Col xs={12} lg={6}>
              <Card><Statistic title="待办" value={counts.TODO} prefix={<InboxOutlined />} /></Card>
            </Col>
            <Col xs={12} lg={6}>
              <Card><Statistic title="进行中" value={counts.IN_PROGRESS} prefix={<ClockCircleOutlined />} /></Card>
            </Col>
            <Col xs={12} lg={6}>
              <Card><Statistic title="已完成" value={counts.DONE} prefix={<CheckCircleOutlined />} suffix={<Text type="secondary">{completionRate}%</Text>} /></Card>
            </Col>
          </Row>

          <Flex className="status-filter-bar" align="center" justify="space-between" gap={16}>
            <Text strong>任务状态</Text>
            <div className="status-filter-scroll">
              <Segmented<FilterKey>
                className="status-filters"
                value={activeFilter}
                options={FILTERS.map(({ key, label, icon }) => ({ value: key, label, icon }))}
                onChange={setActiveFilter}
              />
            </div>
          </Flex>

          <Card
            className="task-card"
            title={<Space><span>{activeFilterLabel}</span><Text type="secondary">{filteredTasks.length} 项</Text></Space>}
            extra={(
              <Space>
                <Input
                  allowClear
                  className="task-search"
                  prefix={<SearchOutlined />}
                  placeholder="搜索标题或说明"
                  value={searchQuery}
                  onChange={(event) => setSearchQuery(event.target.value)}
                />
                <Tooltip title="刷新任务">
                  <Button
                    icon={<ReloadOutlined spin={refreshing} />}
                    aria-label="刷新任务"
                    loading={refreshing}
                    onClick={() => void loadTasks(true)}
                  />
                </Tooltip>
              </Space>
            )}
          >
            {pageError && (
              <Alert
                className="page-alert"
                type="error"
                showIcon
                title="任务加载失败"
                description={pageError}
                action={<Button size="small" danger onClick={() => void loadTasks()}>重新加载</Button>}
              />
            )}

            {!pageError && (
              <Table<Task>
                rowKey="id"
                columns={columns}
                dataSource={filteredTasks}
                loading={loading ? { indicator: <Spin size="large" />, description: '正在读取任务' } : false}
                pagination={false}
                scroll={{ x: 820 }}
                locale={{
                  emptyText: (
                    <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={emptyDescription}>
                      {searchQuery ? (
                        <Button onClick={() => setSearchQuery('')}>清除搜索</Button>
                      ) : (
                        <Button type="primary" icon={<PlusOutlined />} onClick={() => openDialog({ type: 'create' })}>创建任务</Button>
                      )}
                    </Empty>
                  ),
                }}
              />
            )}
          </Card>
        </Content>
      </Layout>

      {dialog?.type === 'create' && (
        <TaskDialog mode="create" busy={busy} error={actionError} onClose={closeDialog} onSubmit={handleCreate} />
      )}
      {dialog?.type === 'edit' && (
        <TaskDialog
          mode="edit"
          task={dialog.task}
          busy={busy}
          error={actionError}
          onClose={closeDialog}
          onSubmit={(payload) => handleUpdate(dialog.task, payload)}
        />
      )}
      {dialog?.type === 'delete' && (
        <DeleteDialog
          task={dialog.task}
          busy={busy}
          error={actionError}
          onClose={closeDialog}
          onConfirm={() => handleDelete(dialog.task)}
        />
      )}
    </Layout>
  )
}
