import { useState } from 'react'
import { Button, Dropdown, Layout, Menu, Tooltip, Typography } from 'antd'
import {
  FileTextOutlined,
  LeftOutlined,
  MenuOutlined,
  MessageOutlined,
  RightOutlined,
  SettingOutlined,
  ToolOutlined,
  TrophyOutlined,
} from '@ant-design/icons'
import { ChatHome } from './components/ChatHome'
import { ModelSettings } from './components/ModelSettings'
import { PromptSettings } from './components/PromptSettings'
import { ToolCatalog } from './components/ToolCatalog'

const { Sider } = Layout
const { Text } = Typography

type PageKey = 'assistant' | 'tools' | 'models' | 'prompt'

const PAGE_SUMMARIES: Record<PageKey, { title: string; description: string }> = {
  assistant: {
    title: '峡谷助手',
    description: '随时了解英雄、技能、分路与峡谷故事。',
  },
  tools: {
    title: '能力目录',
    description: '查看模型当前可以调用的工具和参数。',
  },
  models: {
    title: '模型路由',
    description: '管理当前对话使用的文本模型。',
  },
  prompt: {
    title: '助手行为',
    description: '配置模型请求使用的系统提示词。',
  },
}

export default function App() {
  const [activePage, setActivePage] = useState<PageKey>('assistant')
  const [navExpanded, setNavExpanded] = useState(false)
  const showingAssistant = activePage === 'assistant'
  const pageSummary = PAGE_SUMMARIES[activePage]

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
          <span className="brand-mark"><TrophyOutlined /></span>
          {navExpanded && <span className="brand-name">英雄联盟助手</span>}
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
              key: 'tools',
              icon: <ToolOutlined />,
              label: '工具目录',
            },
            {
              key: 'models',
              icon: <SettingOutlined />,
              label: '模型设置',
            },
            {
              key: 'prompt',
              icon: <FileTextOutlined />,
              label: '提示词设置',
            },
          ]}
        />

        {navExpanded && (
          <div className="sidebar-summary">
            <Text strong>{pageSummary.title}</Text>
            <Text>{pageSummary.description}</Text>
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
            <span className="brand-mark"><TrophyOutlined /></span>
            <Text strong>英雄联盟助手</Text>
          </div>
          <Dropdown
            trigger={['click']}
            menu={{
              selectedKeys: [activePage],
              onClick: ({ key }) => setActivePage(key as PageKey),
              items: [
                { key: 'assistant', icon: <MessageOutlined />, label: '智能对话' },
                { key: 'tools', icon: <ToolOutlined />, label: '工具目录' },
                { key: 'models', icon: <SettingOutlined />, label: '模型设置' },
                { key: 'prompt', icon: <FileTextOutlined />, label: '提示词设置' },
              ],
            }}
          >
            <Button type="text" icon={<MenuOutlined />} aria-label="切换页面" />
          </Dropdown>
        </header>

        <div className={`page-view${showingAssistant ? '' : ' page-view-hidden'}`}>
          <ChatHome />
        </div>
        <div className={`page-view${activePage === 'models' ? '' : ' page-view-hidden'}`}>
          <ModelSettings />
        </div>
        <div className={`page-view${activePage === 'tools' ? '' : ' page-view-hidden'}`}>
          <ToolCatalog />
        </div>
        <div className={`page-view${activePage === 'prompt' ? '' : ' page-view-hidden'}`}>
          <PromptSettings />
        </div>
      </Layout>
    </Layout>
  )
}
