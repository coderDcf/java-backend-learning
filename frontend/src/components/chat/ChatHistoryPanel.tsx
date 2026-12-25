import type { UIEvent } from 'react'
import { Alert, Button, Empty, Flex, Input, Popconfirm, Spin, Tooltip, Typography } from 'antd'
import {
  CloseOutlined,
  DeleteOutlined,
  HistoryOutlined,
  LoadingOutlined,
  PlusOutlined,
  ReloadOutlined,
  SearchOutlined,
} from '@ant-design/icons'
import type { ConversationSummary } from '../../api/history'

const { Text } = Typography

function formatTime(value: string): string {
  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(new Date(value))
}

export function ChatHistoryPanel({
  sessions,
  filteredSessions,
  historyLoading,
  historyLoadingMore,
  historyError,
  historyQuery,
  selectedAgentId,
  responding,
  activeSessionId,
  messageCount,
  openingSessionId,
  deletingSessionId,
  generationStatus,
  onClose,
  onStartNew,
  onQueryChange,
  onRefresh,
  onScroll,
  onOpenConversation,
  onDeleteConversation,
}: {
  sessions: ConversationSummary[]
  filteredSessions: ConversationSummary[]
  historyLoading: boolean
  historyLoadingMore: boolean
  historyError: string | null
  historyQuery: string
  selectedAgentId: number | null
  responding: boolean
  activeSessionId: string
  messageCount: number
  openingSessionId: string | null
  deletingSessionId: string | null
  generationStatus: string | null
  onClose: () => void
  onStartNew: () => void
  onQueryChange: (query: string) => void
  onRefresh: () => void
  onScroll: (event: UIEvent<HTMLDivElement>) => void
  onOpenConversation: (session: ConversationSummary) => void
  onDeleteConversation: (session: ConversationSummary) => void
}) {
  return (
    <aside className="history-panel" aria-label="历史对话">
      <header className="history-panel-header">
        <div>
          <span className="history-panel-mark"><HistoryOutlined /></span>
          <div>
            <Text strong>历史对话</Text>
            <Text>{historyLoading ? '正在同步' : `已加载 ${sessions.length} 个会话`}</Text>
          </div>
        </div>
        <Tooltip title="关闭历史">
          <Button
            className="history-panel-close"
            type="text"
            icon={<CloseOutlined />}
            aria-label="关闭历史对话"
            onClick={onClose}
          />
        </Tooltip>
      </header>

      <Button
        className="history-new-button"
        type="primary"
        icon={<PlusOutlined />}
        disabled={selectedAgentId === null}
        onClick={onStartNew}
      >
        新对话
      </Button>

      <Input
        className="history-search"
        allowClear
        prefix={<SearchOutlined />}
        placeholder="搜索历史对话"
        aria-label="搜索历史对话"
        value={historyQuery}
        onChange={(event) => onQueryChange(event.target.value)}
      />

      <div className="history-list-heading">
        <Text>最近</Text>
        <Tooltip title="刷新历史">
          <Button
            type="text"
            icon={<ReloadOutlined spin={historyLoading} />}
            aria-label="刷新历史对话"
            onClick={onRefresh}
          />
        </Tooltip>
      </div>

      {historyError && (
        <Alert className="chat-history-error" type="error" showIcon title={historyError} />
      )}

      {historyLoading && sessions.length === 0 ? (
        <Flex className="chat-history-loading" align="center" justify="center"><Spin /></Flex>
      ) : filteredSessions.length === 0 ? (
        <Empty
          image={Empty.PRESENTED_IMAGE_SIMPLE}
          description={historyQuery ? '没有匹配的对话' : '开始第一次对话吧'}
        />
      ) : (
        <div className="history-panel-list" onScroll={onScroll}>
          {filteredSessions.map((session) => {
            const generating = responding && session.sessionId === activeSessionId
            return (
              <div
                key={session.sessionId}
                className={`history-panel-row${session.sessionId === activeSessionId && messageCount > 0 ? ' is-active' : ''}${generating ? ' is-loading' : ''}`}
              >
                <button
                  type="button"
                  className="history-panel-open"
                  disabled={responding || openingSessionId !== null || deletingSessionId !== null}
                  onClick={() => onOpenConversation(session)}
                >
                  <span className="history-panel-row-main">
                    <span className="history-panel-row-title">
                      {(generating || openingSessionId === session.sessionId) && <LoadingOutlined spin />}
                      {session.title}
                    </span>
                    {generating && (
                      <span className="history-panel-row-preview">
                        {generationStatus ?? '正在生成回答'}
                      </span>
                    )}
                  </span>
                  <span className="history-panel-row-time">
                    {generating ? '生成中' : formatTime(session.updatedAt)}
                  </span>
                </button>
                <Popconfirm
                  title="删除这个对话？"
                  description="消息和工具调用记录将永久删除。"
                  okText="删除"
                  cancelText="取消"
                  okButtonProps={{ danger: true }}
                  placement="right"
                  onConfirm={() => onDeleteConversation(session)}
                >
                  <Tooltip title="删除对话">
                    <Button
                      className="history-delete-button"
                      type="text"
                      danger
                      icon={<DeleteOutlined />}
                      loading={deletingSessionId === session.sessionId}
                      disabled={responding || deletingSessionId !== null}
                      aria-label={`删除对话：${session.title}`}
                    />
                  </Tooltip>
                </Popconfirm>
              </div>
            )
          })}
          {historyLoadingMore && (
            <div className="history-load-more" role="status">
              <LoadingOutlined spin />
              <Text>正在加载更多</Text>
            </div>
          )}
        </div>
      )}
    </aside>
  )
}
