import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  App as AntdApp,
  Alert,
  Button,
  Flex,
  Input,
  Space,
  Spin,
  Typography,
} from 'antd'
import {
  FileTextOutlined,
  ReloadOutlined,
  SaveOutlined,
  UndoOutlined,
} from '@ant-design/icons'
import {
  getSystemPrompt,
  updateSystemPrompt,
  type SystemPromptSettings,
} from '../api/promptSettings'

const { Text, Title } = Typography
const MAX_PROMPT_LENGTH = 20000

function formatUpdatedAt(value: string | null): string {
  if (!value) return '尚未记录更新时间'
  return `更新于 ${new Intl.DateTimeFormat('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(new Date(value))}`
}

export function PromptSettings() {
  const { message } = AntdApp.useApp()
  const [settings, setSettings] = useState<SystemPromptSettings | null>(null)
  const [prompt, setPrompt] = useState('')
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const changed = settings !== null && prompt !== settings.systemPrompt
  const promptValid = prompt.trim().length > 0 && prompt.length <= MAX_PROMPT_LENGTH

  const loadPrompt = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const nextSettings = await getSystemPrompt()
      setSettings(nextSettings)
      setPrompt(nextSettings.systemPrompt)
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : '系统提示词加载失败')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadPrompt()
  }, [loadPrompt])

  const savePrompt = useCallback(async () => {
    if (!changed || !promptValid) return
    setSaving(true)
    setError(null)
    try {
      const nextSettings = await updateSystemPrompt(prompt)
      setSettings(nextSettings)
      setPrompt(nextSettings.systemPrompt)
      void message.success('系统提示词已保存')
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : '系统提示词保存失败')
    } finally {
      setSaving(false)
    }
  }, [changed, message, prompt, promptValid])

  const editorStatus = useMemo(() => {
    if (!prompt.trim()) return '系统提示词不能为空'
    if (prompt.length > MAX_PROMPT_LENGTH) return '内容已超过字符上限'
    return changed ? '有未保存的修改' : '所有修改均已保存'
  }, [changed, prompt])

  return (
    <main className="prompt-settings">
      <header className="prompt-page-header">
        <div>
          <Title level={2}>提示词设置</Title>
        </div>
        <Space>
          <Button
            icon={<ReloadOutlined spin={loading} />}
            disabled={saving}
            onClick={() => void loadPrompt()}
          >
            重新加载
          </Button>
          <Button
            type="primary"
            icon={<SaveOutlined />}
            loading={saving}
            disabled={!changed || !promptValid || loading}
            onClick={() => void savePrompt()}
          >
            保存设置
          </Button>
        </Space>
      </header>

      <section className="prompt-settings-content">
        {error && (
          <Alert
            className="prompt-alert"
            type="error"
            showIcon
            title={error}
            action={<Button size="small" danger onClick={() => void loadPrompt()}>重新加载</Button>}
          />
        )}

        <div className="prompt-context-band">
          <span className="prompt-context-icon"><FileTextOutlined /></span>
          <div>
            <Text strong>英雄联盟介绍助手</Text>
            <Text type="secondary">当前生效版本</Text>
          </div>
          <Text type="secondary">{formatUpdatedAt(settings?.updatedAt ?? null)}</Text>
        </div>

        <div className="prompt-editor-section">
          <Flex className="prompt-editor-heading" align="center" justify="space-between" gap={16}>
            <div>
              <Text strong>系统提示词</Text>
            </div>
            <Button
              type="text"
              icon={<UndoOutlined />}
              disabled={!changed || saving}
              onClick={() => setPrompt(settings?.systemPrompt ?? '')}
            >
              撤销修改
            </Button>
          </Flex>

          {loading && !settings ? (
            <Flex className="prompt-loading" vertical align="center" justify="center" gap={12}>
              <Spin size="large" />
              <Text type="secondary">正在读取系统提示词</Text>
            </Flex>
          ) : (
            <Input.TextArea
              className="prompt-editor"
              value={prompt}
              maxLength={MAX_PROMPT_LENGTH}
              autoSize={{ minRows: 16, maxRows: 28 }}
              aria-label="系统提示词"
              status={!prompt.trim() ? 'error' : undefined}
              onChange={(event) => setPrompt(event.target.value)}
            />
          )}

          <Flex className="prompt-editor-footer" align="center" justify="space-between" gap={16}>
            <Text className={changed ? 'prompt-unsaved' : undefined}>{editorStatus}</Text>
            <Text type="secondary">{prompt.length.toLocaleString('zh-CN')} / {MAX_PROMPT_LENGTH.toLocaleString('zh-CN')}</Text>
          </Flex>
        </div>
      </section>
    </main>
  )
}
