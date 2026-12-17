import { ExclamationCircleOutlined } from '@ant-design/icons'
import { Alert, Modal, Space, Typography } from 'antd'
import type { Task } from '../types/task'

const { Text } = Typography

interface DeleteDialogProps {
  task: Task
  busy: boolean
  error: string | null
  onClose: () => void
  onConfirm: () => Promise<void>
}

export function DeleteDialog({ task, busy, error, onClose, onConfirm }: DeleteDialogProps) {
  return (
    <Modal
      open
      title={<Space><ExclamationCircleOutlined className="delete-dialog-icon" />删除任务</Space>}
      okText="确认删除"
      cancelText="保留任务"
      okButtonProps={{ danger: true }}
      confirmLoading={busy}
      closable={!busy}
      keyboard={!busy}
      mask={{ closable: !busy }}
      onCancel={onClose}
      onOk={() => void onConfirm()}
    >
      <Space orientation="vertical" size="middle" className="delete-dialog-content">
        <Text>确定删除“<Text strong>{task.title}</Text>”吗？此操作无法撤销。</Text>
        {error && <Alert type="error" showIcon title={error} />}
      </Space>
    </Modal>
  )
}
