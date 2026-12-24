import { useState } from 'react'
import { Alert, Button, Form, Input, Spin, Typography } from 'antd'
import { LockOutlined, RobotOutlined, SafetyCertificateOutlined, UserOutlined } from '@ant-design/icons'
import { useAuth } from '../contexts/AuthContext'

const { Text, Title } = Typography

interface LoginValues {
  username: string
  password: string
}

export function LoginScreen() {
  const { loading, error, login } = useAuth()
  const [submitting, setSubmitting] = useState(false)

  if (loading) {
    return (
      <main className="auth-loading" aria-label="正在读取登录状态">
        <Spin size="large" />
      </main>
    )
  }

  const handleLogin = async (values: LoginValues) => {
    setSubmitting(true)
    try {
      await login(values.username, values.password)
    } catch {
      // AuthContext exposes the server message in the form alert.
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main className="login-screen">
      <section className="login-identity">
        <div className="login-brand-line">
          <span className="brand-mark"><RobotOutlined /></span>
          <Text>Agent 工作台</Text>
        </div>
        <div className="login-intro">
          <Title level={1}>进入 Agent 工作区</Title>
          <Text>对话记录按账号独立保存，配置与知识资源由团队共享。</Text>
        </div>
        <div className="login-status" aria-hidden="true">
          <span><SafetyCertificateOutlined /></span>
          <div>
            <Text strong>受保护的工作会话</Text>
            <Text>Session / CSRF / 角色权限</Text>
          </div>
        </div>
      </section>

      <section className="login-form-section">
        <div className="login-form-shell">
          <div>
            <Title level={2}>登录</Title>
            <Text type="secondary">使用工作台账号继续</Text>
          </div>
          {error && <Alert type="error" showIcon message={error} />}
          <Form<LoginValues>
            layout="vertical"
            requiredMark={false}
            onFinish={(values) => void handleLogin(values)}
          >
            <Form.Item label="用户名" name="username" rules={[{ required: true, message: '请输入用户名' }]}>
              <Input prefix={<UserOutlined />} autoComplete="username" autoFocus maxLength={80} />
            </Form.Item>
            <Form.Item label="密码" name="password" rules={[{ required: true, message: '请输入密码' }]}>
              <Input.Password prefix={<LockOutlined />} autoComplete="current-password" maxLength={200} />
            </Form.Item>
            <Button type="primary" htmlType="submit" block loading={submitting}>
              登录工作台
            </Button>
          </Form>
        </div>
      </section>
    </main>
  )
}
