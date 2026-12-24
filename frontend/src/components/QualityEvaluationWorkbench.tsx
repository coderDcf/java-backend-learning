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
  Progress,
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
  EyeOutlined,
  PlayCircleOutlined,
  PlusOutlined,
  ReloadOutlined,
} from '@ant-design/icons'
import {
  createDataset,
  createDatasetVersion,
  createExperiment,
  getDataset,
  getDatasets,
  getExperiment,
  getExperiments,
  type CaseRunDetails,
  type DatasetDetails,
  type DatasetInput,
  type DatasetSummary,
  type EvaluationRuleType,
  type ExperimentDetails,
  type ExperimentStatus,
  type ExperimentSummary,
} from '../api/qualityEvaluations'
import { useAgentWorkspace } from '../contexts/AgentWorkspaceContext'

const { Paragraph, Text, Title } = Typography
const { TextArea } = Input

interface DatasetFormValues {
  name: string
  description?: string
  passingScore: number
  cases: Array<{
    name: string
    userInput: string
    expectedAnswer?: string
    referenceFactsText?: string
    priority: 'LOW' | 'NORMAL' | 'HIGH' | 'CRITICAL'
  }>
  metrics: Array<{
    name: string
    type: EvaluationRuleType
    configurationText?: string
    weight: number
    required: boolean
  }>
}

const RULE_OPTIONS: Array<{ value: EvaluationRuleType; label: string }> = [
  { value: 'EXPECTED_ANSWER', label: '期望答案完全一致' },
  { value: 'REFERENCE_FACTS', label: '参考事实全部命中' },
  { value: 'CONTAINS_ALL', label: '包含全部内容' },
  { value: 'CONTAINS_ANY', label: '包含任一内容' },
  { value: 'NOT_CONTAINS', label: '不包含内容' },
  { value: 'REGEX', label: '正则匹配' },
  { value: 'MAX_DURATION_MS', label: '最大耗时（ms）' },
  { value: 'MAX_TOTAL_TOKENS', label: '最大 Token' },
  { value: 'REQUIRED_TOOL', label: '必须调用工具' },
  { value: 'FORBIDDEN_TOOL', label: '禁止调用工具' },
  { value: 'MIN_CITATIONS', label: '最少引用数' },
  { value: 'JSON_VALID', label: '有效 JSON' },
]

const VALUE_RULES = new Set<EvaluationRuleType>([
  'CONTAINS_ALL',
  'CONTAINS_ANY',
  'NOT_CONTAINS',
  'REQUIRED_TOOL',
  'FORBIDDEN_TOOL',
])
const THRESHOLD_RULES = new Set<EvaluationRuleType>([
  'MAX_DURATION_MS',
  'MAX_TOTAL_TOKENS',
  'MIN_CITATIONS',
])

export function QualityEvaluationWorkbench({ readOnly = false }: { readOnly?: boolean }) {
  const { message } = AntdApp.useApp()
  const { selectedAgent, error: agentError } = useAgentWorkspace()
  const selectedAgentId = selectedAgent?.id ?? null
  const [form] = Form.useForm<DatasetFormValues>()
  const [datasets, setDatasets] = useState<DatasetSummary[]>([])
  const [experiments, setExperiments] = useState<ExperimentSummary[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [editorOpen, setEditorOpen] = useState(false)
  const [editingDataset, setEditingDataset] = useState<DatasetDetails | null>(null)
  const [saving, setSaving] = useState(false)
  const [runningDatasetId, setRunningDatasetId] = useState<number | null>(null)
  const [detailsOpen, setDetailsOpen] = useState(false)
  const [details, setDetails] = useState<ExperimentDetails | null>(null)
  const [detailsLoading, setDetailsLoading] = useState(false)

  const loadData = useCallback(async (quiet = false) => {
    if (!quiet) setLoading(true)
    setError(null)
    try {
      const [nextDatasets, nextExperiments] = await Promise.all([
        getDatasets(),
        selectedAgentId === null ? Promise.resolve([]) : getExperiments(selectedAgentId),
      ])
      setDatasets(nextDatasets)
      setExperiments(nextExperiments)
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : '质量评测数据加载失败')
    } finally {
      if (!quiet) setLoading(false)
    }
  }, [selectedAgentId])

  useEffect(() => {
    void loadData()
  }, [loadData])

  useEffect(() => {
    if (!experiments.some((item) => item.status === 'QUEUED' || item.status === 'PROCESSING')) return
    const timer = window.setInterval(() => void loadData(true), 2000)
    return () => window.clearInterval(timer)
  }, [experiments, loadData])

  useEffect(() => {
    const status = details?.summary.status
    if (!detailsOpen || selectedAgentId === null || !details || (status !== 'QUEUED' && status !== 'PROCESSING')) return
    const timer = window.setInterval(() => {
      void getExperiment(selectedAgentId, details.summary.id).then(setDetails).catch(() => undefined)
    }, 2000)
    return () => window.clearInterval(timer)
  }, [details, detailsOpen, selectedAgentId])

  const openCreate = () => {
    setEditingDataset(null)
    form.setFieldsValue(defaultDatasetForm())
    setEditorOpen(true)
  }

  const openEdit = async (datasetId: number) => {
    setSaving(true)
    try {
      const dataset = await getDataset(datasetId)
      setEditingDataset(dataset)
      form.setFieldsValue(toFormValues(dataset))
      setEditorOpen(true)
    } catch (loadError) {
      void message.error(loadError instanceof Error ? loadError.message : '测试集读取失败')
    } finally {
      setSaving(false)
    }
  }

  const saveDataset = async () => {
    let values: DatasetFormValues
    try {
      values = await form.validateFields()
    } catch {
      return
    }
    setSaving(true)
    try {
      const input = toDatasetInput(values)
      if (editingDataset) {
        await createDatasetVersion(editingDataset.id, input)
      } else {
        await createDataset(input)
      }
      setEditorOpen(false)
      await loadData(true)
      void message.success(editingDataset ? '测试集新版本已创建' : '测试集已创建')
    } catch (saveError) {
      void message.error(saveError instanceof Error ? saveError.message : '测试集保存失败')
    } finally {
      setSaving(false)
    }
  }

  const runDataset = async (dataset: DatasetSummary) => {
    if (selectedAgentId === null || selectedAgent === null) {
      void message.warning('请先选择 Agent')
      return
    }
    setRunningDatasetId(dataset.id)
    try {
      await createExperiment(
        dataset.latestVersionId,
        selectedAgentId,
        `${dataset.name} v${dataset.latestVersion} · ${selectedAgent.name}`,
      )
      await loadData(true)
      void message.success('评测批次已提交')
    } catch (runError) {
      void message.error(runError instanceof Error ? runError.message : '评测批次提交失败')
    } finally {
      setRunningDatasetId(null)
    }
  }

  const openDetails = async (experimentId: number) => {
    if (selectedAgentId === null) return
    setDetailsOpen(true)
    setDetailsLoading(true)
    try {
      setDetails(await getExperiment(selectedAgentId, experimentId))
    } catch (loadError) {
      void message.error(loadError instanceof Error ? loadError.message : '评测结果读取失败')
    } finally {
      setDetailsLoading(false)
    }
  }

  const datasetColumns: TableColumnsType<DatasetSummary> = [
    {
      title: '测试集',
      key: 'dataset',
      render: (_, dataset) => (
        <div className="quality-eval-primary-cell">
          <Text strong>{dataset.name}</Text>
          <Text type="secondary">{dataset.description || '暂无说明'}</Text>
        </div>
      ),
    },
    {
      title: '版本',
      width: 100,
      render: (_, dataset) => <Tag>v{dataset.latestVersion}</Tag>,
    },
    {
      title: '用例 / 规则',
      width: 150,
      render: (_, dataset) => <Text>{dataset.caseCount} / {dataset.metricCount}</Text>,
    },
    {
      title: '通过线',
      width: 100,
      render: (_, dataset) => <Text>{dataset.passingScore} 分</Text>,
    },
    {
      title: '操作',
      key: 'actions',
      width: 110,
      render: (_, dataset) => (
        <Space size={2}>
          {!readOnly && (
            <>
          <Tooltip title="编辑并创建新版本">
            <Button type="text" icon={<EditOutlined />} onClick={() => void openEdit(dataset.id)} />
          </Tooltip>
          <Tooltip title={selectedAgent ? `使用 ${selectedAgent.name} 运行` : '请先选择 Agent'}>
            <Button
              type="text"
              icon={<PlayCircleOutlined />}
              disabled={!selectedAgent}
              loading={runningDatasetId === dataset.id}
              onClick={() => void runDataset(dataset)}
            />
          </Tooltip>
            </>
          )}
        </Space>
      ),
    },
  ]

  const experimentColumns: TableColumnsType<ExperimentSummary> = [
    {
      title: '批次',
      key: 'experiment',
      render: (_, experiment) => (
        <div className="quality-eval-primary-cell">
          <Text strong>{experiment.name}</Text>
          <Text type="secondary">{experiment.datasetName} v{experiment.datasetVersion}</Text>
        </div>
      ),
    },
    {
      title: '状态',
      width: 100,
      render: (_, experiment) => (
        <Tag color={experimentStatusColor(experiment.status)}>{experimentStatusLabel(experiment.status)}</Tag>
      ),
    },
    {
      title: '进度',
      width: 180,
      render: (_, experiment) => (
        <Progress
          size="small"
          percent={experiment.totalCases === 0
            ? 0
            : Math.round(experiment.completedCases * 100 / experiment.totalCases)}
          format={() => `${experiment.completedCases}/${experiment.totalCases}`}
        />
      ),
    },
    {
      title: '得分',
      width: 100,
      render: (_, experiment) => experiment.averageScore === null ? '-' : `${experiment.averageScore.toFixed(1)}`,
    },
    {
      title: '通过',
      width: 100,
      render: (_, experiment) => `${experiment.passedCases}/${experiment.totalCases}`,
    },
    {
      title: '',
      width: 60,
      render: (_, experiment) => (
        <Tooltip title="查看结果">
          <Button type="text" icon={<EyeOutlined />} onClick={() => void openDetails(experiment.id)} />
        </Tooltip>
      ),
    },
  ]

  return (
    <main className="quality-evaluation-page">
      <header className="quality-evaluation-header">
        <div>
          <Text type="secondary">{selectedAgent?.name ?? '未选择 Agent'}</Text>
          <Title level={2}>质量评测</Title>
        </div>
        <Space>
          <Tooltip title="刷新">
            <Button icon={<ReloadOutlined />} loading={loading} onClick={() => void loadData()} />
          </Tooltip>
          {!readOnly && <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>创建测试集</Button>}
        </Space>
      </header>

      {(error || agentError) && <Alert type="error" showIcon title={error ?? agentError} />}

      <section className="quality-evaluation-section">
        <div className="quality-evaluation-section-heading">
          <div><Text strong>测试集</Text><Text type="secondary">版本化用例与确定性规则</Text></div>
          <Tag>{datasets.length}</Tag>
        </div>
        <Table<DatasetSummary>
          rowKey="id"
          loading={loading}
          columns={readOnly ? datasetColumns.filter((column) => column.key !== 'actions') : datasetColumns}
          dataSource={datasets}
          pagination={false}
          scroll={{ x: 760 }}
          locale={{ emptyText: <Empty description="尚未创建测试集" /> }}
        />
      </section>

      <section className="quality-evaluation-section">
        <div className="quality-evaluation-section-heading">
          <div><Text strong>评测批次</Text><Text type="secondary">{selectedAgent?.name ?? '选择 Agent 后显示运行结果'}</Text></div>
          <Tag>{experiments.length}</Tag>
        </div>
        <Table<ExperimentSummary>
          rowKey="id"
          columns={experimentColumns}
          dataSource={experiments}
          pagination={{ pageSize: 10, hideOnSinglePage: true }}
          scroll={{ x: 860 }}
          locale={{ emptyText: <Empty description={selectedAgent ? '尚未运行评测' : '请先选择 Agent'} /> }}
        />
      </section>

      <Modal
        className="quality-evaluation-editor"
        open={editorOpen}
        title={editingDataset ? `编辑 ${editingDataset.name} · 创建新版本` : '创建测试集'}
        width={920}
        okText={editingDataset ? '创建新版本' : '创建'}
        confirmLoading={saving}
        destroyOnHidden
        onOk={() => void saveDataset()}
        onCancel={() => setEditorOpen(false)}
      >
        <Form<DatasetFormValues> form={form} layout="vertical" requiredMark={false}>
          <div className="quality-eval-form-grid">
            <Form.Item label="名称" name="name" rules={[{ required: true }, { max: 160 }]}>
              <Input placeholder="例如：Agent 基础回归" />
            </Form.Item>
            <Form.Item label="通过分数" name="passingScore" rules={[{ required: true }]}>
              <InputNumber min={0} max={100} precision={0} />
            </Form.Item>
          </div>
          <Form.Item label="说明" name="description"><Input placeholder="测试范围和使用场景" /></Form.Item>

          <div className="quality-eval-form-list-heading"><Text strong>测试用例</Text></div>
          <Form.List name="cases">
            {(fields, { add, remove }) => (
              <>
                {fields.map(({ key, name }) => (
                  <div className="quality-eval-form-row" key={key}>
                    <div className="quality-eval-form-row-title">
                      <Text strong>用例 {name + 1}</Text>
                      {fields.length > 1 && <Button type="text" danger icon={<DeleteOutlined />} onClick={() => remove(name)} />}
                    </div>
                    <div className="quality-eval-form-grid">
                      <Form.Item label="名称" name={[name, 'name']} rules={[{ required: true }]}><Input /></Form.Item>
                      <Form.Item label="优先级" name={[name, 'priority']} rules={[{ required: true }]}>
                        <Select options={[
                          { value: 'LOW', label: '低' },
                          { value: 'NORMAL', label: '普通' },
                          { value: 'HIGH', label: '高' },
                          { value: 'CRITICAL', label: '关键' },
                        ]} />
                      </Form.Item>
                    </div>
                    <Form.Item label="用户输入" name={[name, 'userInput']} rules={[{ required: true }]}><TextArea rows={2} /></Form.Item>
                    <Form.Item label="期望答案" name={[name, 'expectedAnswer']}><TextArea rows={2} /></Form.Item>
                    <Form.Item label="参考事实" name={[name, 'referenceFactsText']} extra="每行一条"><TextArea rows={2} /></Form.Item>
                  </div>
                ))}
                <Button block icon={<PlusOutlined />} onClick={() => add(defaultCase())}>添加用例</Button>
              </>
            )}
          </Form.List>

          <div className="quality-eval-form-list-heading"><Text strong>评分规则</Text></div>
          <Form.List name="metrics">
            {(fields, { add, remove }) => (
              <>
                {fields.map(({ key, name }) => (
                  <div className="quality-eval-form-row" key={key}>
                    <div className="quality-eval-form-row-title">
                      <Text strong>规则 {name + 1}</Text>
                      {fields.length > 1 && <Button type="text" danger icon={<DeleteOutlined />} onClick={() => remove(name)} />}
                    </div>
                    <div className="quality-eval-form-grid quality-eval-form-grid-rule">
                      <Form.Item label="名称" name={[name, 'name']} rules={[{ required: true }]}><Input /></Form.Item>
                      <Form.Item label="类型" name={[name, 'type']} rules={[{ required: true }]}><Select options={RULE_OPTIONS} /></Form.Item>
                      <Form.Item label="权重" name={[name, 'weight']} rules={[{ required: true }]}><InputNumber min={1} max={100} /></Form.Item>
                      <Form.Item label="必过" name={[name, 'required']} valuePropName="checked"><Switch /></Form.Item>
                    </div>
                    <Form.Item shouldUpdate noStyle>
                      {() => {
                        const type = form.getFieldValue(['metrics', name, 'type']) as EvaluationRuleType
                        if (!needsConfiguration(type)) return null
                        return (
                          <Form.Item
                            label={THRESHOLD_RULES.has(type) ? '阈值' : type === 'REGEX' ? '正则表达式' : '匹配内容'}
                            name={[name, 'configurationText']}
                            rules={[{ required: true }]}
                            extra={VALUE_RULES.has(type) ? '每行一项' : undefined}
                          >
                            {VALUE_RULES.has(type) ? <TextArea rows={2} /> : <Input />}
                          </Form.Item>
                        )
                      }}
                    </Form.Item>
                  </div>
                ))}
                <Button block icon={<PlusOutlined />} onClick={() => add(defaultMetric())}>添加评分规则</Button>
              </>
            )}
          </Form.List>
        </Form>
      </Modal>

      <Drawer
        className="quality-evaluation-results"
        open={detailsOpen}
        title={details?.summary.name ?? '评测结果'}
        size="min(980px, 96vw)"
        onClose={() => setDetailsOpen(false)}
      >
        {detailsLoading ? <div className="quality-eval-loading"><Spin /></div> : details && (
          <>
            <div className="quality-eval-result-summary">
              <span><strong>{details.summary.averageScore?.toFixed(1) ?? '-'}</strong><small>平均分</small></span>
              <span><strong>{details.summary.passedCases}/{details.summary.totalCases}</strong><small>通过用例</small></span>
              <span><strong>{experimentStatusLabel(details.summary.status)}</strong><small>批次状态</small></span>
            </div>
            <Table<CaseRunDetails>
              rowKey="id"
              dataSource={details.caseRuns}
              pagination={false}
              columns={caseRunColumns}
              expandable={{ expandedRowRender: renderCaseDetails }}
              scroll={{ x: 760 }}
            />
          </>
        )}
      </Drawer>
    </main>
  )
}

const caseRunColumns: TableColumnsType<CaseRunDetails> = [
  { title: '用例', dataIndex: 'caseName', key: 'caseName' },
  { title: '优先级', dataIndex: 'priority', width: 90, render: (value: string) => <Tag>{value}</Tag> },
  {
    title: '结果',
    width: 90,
    render: (_, run) => run.passed === null
      ? <Tag>{run.status}</Tag>
      : <Tag color={run.passed ? 'success' : 'error'}>{run.passed ? '通过' : '未通过'}</Tag>,
  },
  { title: '得分', dataIndex: 'score', width: 80, render: (value: number | null) => value === null ? '-' : value.toFixed(1) },
  { title: '耗时', dataIndex: 'durationMs', width: 100, render: (value: number | null) => value === null ? '-' : `${value} ms` },
  { title: '追踪', dataIndex: 'traceRunId', width: 80, render: (value: number | null) => value === null ? '-' : `#${value}` },
]

function renderCaseDetails(run: CaseRunDetails) {
  return (
    <div className="quality-eval-case-details">
      <div><Text type="secondary">输入</Text><Paragraph>{run.userInput}</Paragraph></div>
      <div><Text type="secondary">期望</Text><Paragraph>{run.expectedAnswer || '未配置'}</Paragraph></div>
      <div><Text type="secondary">回答</Text><Paragraph>{run.responseText || run.errorMessage || '尚未产生回答'}</Paragraph></div>
      <div className="quality-eval-score-list">
        {run.scores.map((score) => (
          <div key={score.id}>
            <Tag color={score.passed ? 'success' : 'error'}>{score.passed ? '通过' : '失败'}</Tag>
            <Text strong>{score.metricName}</Text>
            <Text type="secondary">{score.reason}</Text>
          </div>
        ))}
      </div>
    </div>
  )
}

function defaultDatasetForm(): DatasetFormValues {
  return {
    name: '',
    description: '',
    passingScore: 80,
    cases: [defaultCase()],
    metrics: [defaultMetric()],
  }
}

function defaultCase(): DatasetFormValues['cases'][number] {
  return { name: '', userInput: '', expectedAnswer: '', referenceFactsText: '', priority: 'NORMAL' }
}

function defaultMetric(): DatasetFormValues['metrics'][number] {
  return { name: '关键内容', type: 'CONTAINS_ALL', configurationText: '', weight: 1, required: true }
}

function toFormValues(dataset: DatasetDetails): DatasetFormValues {
  return {
    name: dataset.name,
    description: dataset.description ?? '',
    passingScore: dataset.version.passingScore,
    cases: dataset.version.cases.map((item) => ({
      name: item.name,
      userInput: item.userInput,
      expectedAnswer: item.expectedAnswer ?? '',
      referenceFactsText: item.referenceFacts.join('\n'),
      priority: item.priority,
    })),
    metrics: dataset.version.metrics.map((metric) => ({
      name: metric.name,
      type: metric.type,
      configurationText: configurationText(metric.type, metric.configuration),
      weight: metric.weight,
      required: metric.required,
    })),
  }
}

function toDatasetInput(values: DatasetFormValues): DatasetInput {
  return {
    name: values.name.trim(),
    description: values.description?.trim() || null,
    passingScore: values.passingScore,
    cases: values.cases.map((item) => ({
      name: item.name.trim(),
      userInput: item.userInput.trim(),
      expectedAnswer: item.expectedAnswer?.trim() || null,
      referenceFacts: lines(item.referenceFactsText),
      priority: item.priority,
    })),
    metrics: values.metrics.map((metric) => ({
      name: metric.name.trim(),
      type: metric.type,
      configuration: {
        values: VALUE_RULES.has(metric.type) ? lines(metric.configurationText) : [],
        pattern: metric.type === 'REGEX' ? metric.configurationText?.trim() || null : null,
        threshold: THRESHOLD_RULES.has(metric.type) ? Number(metric.configurationText) : null,
        caseSensitive: false,
      },
      weight: metric.weight,
      required: metric.required,
    })),
  }
}

function configurationText(type: EvaluationRuleType, configuration: DatasetDetails['version']['metrics'][number]['configuration']): string {
  if (VALUE_RULES.has(type)) return configuration.values.join('\n')
  if (type === 'REGEX') return configuration.pattern ?? ''
  if (THRESHOLD_RULES.has(type)) return configuration.threshold === null ? '' : String(configuration.threshold)
  return ''
}

function needsConfiguration(type: EvaluationRuleType): boolean {
  return VALUE_RULES.has(type) || THRESHOLD_RULES.has(type) || type === 'REGEX'
}

function lines(value?: string): string[] {
  return (value ?? '').split('\n').map((item) => item.trim()).filter(Boolean)
}

function experimentStatusLabel(status: ExperimentStatus): string {
  return ({ QUEUED: '排队中', PROCESSING: '执行中', COMPLETED: '已完成', FAILED: '失败' })[status]
}

function experimentStatusColor(status: ExperimentStatus): string {
  return ({ QUEUED: 'default', PROCESSING: 'processing', COMPLETED: 'success', FAILED: 'error' })[status]
}
