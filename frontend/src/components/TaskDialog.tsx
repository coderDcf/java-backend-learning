import { Alert, Form, Input, Modal } from 'antd'
import type { Task, TaskPayload } from '../types/task'

interface TaskDialogProps {
  mode: 'create' | 'edit'
  task?: Task
  busy: boolean
  error: string | null
  onClose: () => void
  onSubmit: (payload: TaskPayload) => Promise<void>
}

export function TaskDialog({ mode, task, busy, error, onClose, onSubmit }: TaskDialogProps) {
  const [form] = Form.useForm<TaskPayload>()

  return (
    <Modal
      open
      title={mode === 'create' ? '新建任务' : `编辑任务 #${task?.id}`}
      okText={mode === 'create' ? '创建任务' : '保存修改'}
      cancelText="取消"
      confirmLoading={busy}
      closable={!busy}
      keyboard={!busy}
      mask={{ closable: !busy }}
      destroyOnHidden
      onCancel={onClose}
      onOk={() => form.submit()}
    >
      <Form<TaskPayload>
        form={form}
        layout="vertical"
        initialValues={{
          title: task?.title ?? '',
          description: task?.description ?? '',
        }}
        disabled={busy}
        onFinish={(values) => void onSubmit({
          title: values.title.trim(),
          description: values.description.trim(),
        })}
      >
        <Form.Item
          label="任务标题"
          name="title"
          rules={[
            { required: true, whitespace: true, message: '请输入任务标题' },
            { max: 80, message: '任务标题不能超过 80 个字符' },
          ]}
        >
          <Input autoFocus showCount maxLength={80} placeholder="例如：完成接口单元测试" />
        </Form.Item>

        <Form.Item
          label="任务说明"
          name="description"
          rules={[{ max: 400, message: '任务说明不能超过 400 个字符' }]}
        >
          <Input.TextArea showCount maxLength={400} rows={5} placeholder="补充验收标准、相关链接或上下文" />
        </Form.Item>

        {error && <Alert type="error" showIcon title={error} />}
      </Form>
    </Modal>
  )
}
