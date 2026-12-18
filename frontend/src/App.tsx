import { useState } from 'react'
import { Button, Layout, Menu, Tooltip, Typography } from 'antd'
import {
  CodeOutlined,
  LeftOutlined,
  MenuOutlined,
  MessageOutlined,
  RightOutlined,
  SettingOutlined,
} from '@ant-design/icons'
import { ChatHome } from './components/ChatHome'
import { ModelSettings } from './components/ModelSettings'

const { Sider } = Layout
const { Text } = Typography

type PageKey = 'assistant' | 'models'

export default function App() {
  const [activePage, setActivePage] = useState<PageKey>('assistant')
  const [navExpanded, setNavExpanded] = useState(false)
  const showingAssistant = activePage === 'assistant'

  return (
    <Layout className={`app-layout${navExpanded ? ' nav-expanded' : ''}`}>
      <Sider
        className="app-sider"
        width={216}
        collapsedWidth={64}
        collapsed={!navExpanded}
        trigger={null}
        theme="dark"
      >
        <div className="brand">
          <span className="brand-mark"><CodeOutlined /></span>
          {navExpanded && <span className="brand-name">Java 学习助手</span>}
        </div>

        <Menu
          theme="dark"
          mode="inline"
          inlineCollapsed={!navExpanded}
          selectedKeys={[activePage]}
          onClick={({ key }) => setActivePage(key as PageKey)}
          items={[
            {
              key: 'assistant',
              icon: <MessageOutlined />,
              label: '智能对话',
            },
            {
              key: 'models',
              icon: <SettingOutlined />,
              label: '模型设置',
            },
          ]}
        />

        {navExpanded && (
          <div className="sidebar-summary">
            <Text strong>{showingAssistant ? '学习助手' : '模型路由'}</Text>
            <Text>
              {showingAssistant
                ? '把问题留在这里，持续积累你的后端知识脉络。'
                : '管理当前对话使用的文本模型。'}
            </Text>
          </div>
        )}

        <Tooltip title={navExpanded ? '收起菜单' : '展开菜单'} placement="right">
          <Button
            className="nav-collapse-button"
            type="text"
            icon={navExpanded ? <LeftOutlined /> : <RightOutlined />}
            aria-label={navExpanded ? '收起菜单' : '展开菜单'}
            onClick={() => setNavExpanded((expanded) => !expanded)}
          />
        </Tooltip>
      </Sider>

      <Layout className="main-layout">
        <header className={`mobile-nav${showingAssistant ? ' mobile-nav-chat' : ''}`}>
          <div className="mobile-brand">
            <span className="brand-mark"><CodeOutlined /></span>
            <Text strong>Java 学习助手</Text>
          </div>
          <Tooltip title="切换页面">
            <Button
              type="text"
              icon={showingAssistant ? <SettingOutlined /> : <MenuOutlined />}
              aria-label={showingAssistant ? '打开模型设置' : '返回智能对话'}
              onClick={() => setActivePage(showingAssistant ? 'models' : 'assistant')}
            />
          </Tooltip>
        </header>

        <div className={`page-view${showingAssistant ? '' : ' page-view-hidden'}`}>
          <ChatHome />
        </div>
        <div className={`page-view${activePage === 'models' ? '' : ' page-view-hidden'}`}>
          <ModelSettings />
        </div>
      </Layout>
    </Layout>
  )
}
