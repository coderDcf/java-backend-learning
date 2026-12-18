import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  App as AntdApp,
  Alert,
  Button,
  Empty,
  Flex,
  Radio,
  Segmented,
  Space,
  Spin,
  Table,
  Tag,
  Typography,
  type TableColumnsType,
} from 'antd'
import {
  ApiOutlined,
  CheckCircleFilled,
  CloudServerOutlined,
  ReloadOutlined,
  SaveOutlined,
} from '@ant-design/icons'
import { getAvailableModels, selectModel, type ModelCatalog, type ModelOption } from '../api/models'

const { Text, Title } = Typography
type ProviderFilter = 'ALL' | ModelOption['provider']

const PROVIDER_COLORS: Record<ModelOption['provider'], string> = {
  Qwen: 'blue',
  DeepSeek: 'cyan',
  GLM: 'purple',
}

export function ModelSettings() {
  const { message } = AntdApp.useApp()
  const [catalog, setCatalog] = useState<ModelCatalog | null>(null)
  const [selectedModel, setSelectedModel] = useState('')
  const [provider, setProvider] = useState<ProviderFilter>('ALL')
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const loadModels = useCallback(async (refresh = false) => {
    refresh ? setRefreshing(true) : setLoading(true)
    setError(null)
    try {
      const nextCatalog = await getAvailableModels(refresh)
      setCatalog(nextCatalog)
      setSelectedModel(nextCatalog.currentModel)
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : '模型列表加载失败')
    } finally {
      setLoading(false)
      setRefreshing(false)
    }
  }, [])

  useEffect(() => {
    void loadModels()
  }, [loadModels])

  const filteredModels = useMemo(() => (
    catalog?.models.filter((model) => provider === 'ALL' || model.provider === provider) ?? []
  ), [catalog, provider])

  const handleSave = async () => {
    if (!selectedModel || selectedModel === catalog?.currentModel) return
    setSaving(true)
    setError(null)
    try {
      const status = await selectModel(selectedModel)
      setCatalog((current) => current ? { ...current, currentModel: status.model } : current)
      void message.success(`已切换到 ${status.model}`)
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : '模型切换失败')
    } finally {
      setSaving(false)
    }
  }

  const columns: TableColumnsType<ModelOption> = [
    {
      title: '',
      key: 'selection',
      width: 54,
      render: (_, model) => (
        <Radio
          checked={selectedModel === model.id}
          aria-label={`选择 ${model.id}`}
          onChange={() => setSelectedModel(model.id)}
        />
      ),
    },
    {
      title: '模型',
      dataIndex: 'id',
      key: 'id',
      render: (id: string) => (
        <Space size={8} wrap>
          <Text strong>{id}</Text>
          {catalog?.currentModel === id && (
            <Tag color="success" icon={<CheckCircleFilled />}>当前</Tag>
          )}
        </Space>
      ),
    },
    {
      title: '提供方',
      dataIndex: 'provider',
      key: 'provider',
      width: 130,
      render: (value: ModelOption['provider']) => <Tag color={PROVIDER_COLORS[value]}>{value}</Tag>,
    },
    {
      title: '侧重',
      dataIndex: 'profile',
      key: 'profile',
      width: 130,
      render: (value: string) => <Text type="secondary">{value}</Text>,
    },
  ]

  return (
    <main className="model-settings">
      <header className="model-page-header">
        <div>
          <Text type="secondary">Token Plan</Text>
          <Title level={2}>模型设置</Title>
        </div>
        <Space>
          <Button
            icon={<ReloadOutlined spin={refreshing} />}
            loading={refreshing}
            onClick={() => void loadModels(true)}
          >
            刷新
          </Button>
          <Button
            type="primary"
            icon={<SaveOutlined />}
            loading={saving}
            disabled={!selectedModel || selectedModel === catalog?.currentModel}
            onClick={() => void handleSave()}
          >
            应用模型
          </Button>
        </Space>
      </header>

      <section className="model-settings-content">
        <div className="active-model-band">
          <span className="active-model-icon"><CloudServerOutlined /></span>
          <div>
            <Text type="secondary">当前模型</Text>
            <Text strong>{catalog?.currentModel ?? '正在读取'}</Text>
          </div>
          <Tag icon={<ApiOutlined />} color="processing">Token Plan</Tag>
        </div>

        {error && (
          <Alert
            className="model-alert"
            type="error"
            showIcon
            title={error}
            action={<Button size="small" danger onClick={() => void loadModels()}>重新加载</Button>}
          />
        )}

        <Flex className="model-toolbar" align="center" justify="space-between" gap={16}>
          <Text strong>可用文本模型</Text>
          <Segmented<ProviderFilter>
            value={provider}
            options={[
              { value: 'ALL', label: '全部' },
              { value: 'Qwen', label: 'Qwen' },
              { value: 'DeepSeek', label: 'DeepSeek' },
              { value: 'GLM', label: 'GLM' },
            ]}
            onChange={setProvider}
          />
        </Flex>

        <div className="model-table-shell">
          {loading ? (
            <Flex className="model-loading" vertical align="center" justify="center" gap={12}>
              <Spin size="large" />
              <Text type="secondary">正在读取 Token Plan</Text>
            </Flex>
          ) : (
            <Table<ModelOption>
              rowKey="id"
              columns={columns}
              dataSource={filteredModels}
              pagination={false}
              scroll={{ x: 620 }}
              rowClassName={(model) => selectedModel === model.id ? 'model-row-selected' : ''}
              onRow={(model) => ({ onClick: () => setSelectedModel(model.id) })}
              locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="没有可用模型" /> }}
            />
          )}
        </div>
      </section>
    </main>
  )
}
