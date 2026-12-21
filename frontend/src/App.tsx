import { useState } from 'react'
import { Button, Dropdown, Layout, Menu, Tooltip, Typography } from 'antd'
import {
  FileTextOutlined,
  DatabaseOutlined,
  ExperimentOutlined,
  LeftOutlined,
  MenuOutlined,
  MessageOutlined,
  RightOutlined,
  SettingOutlined,
  TableOutlined,
  ToolOutlined,
  TrophyOutlined,
} from '@ant-design/icons'
import { ChatHome } from './components/ChatHome'
import { ModelSettings } from './components/ModelSettings'
import { PromptSettings } from './components/PromptSettings'
import { ToolCatalog } from './components/ToolCatalog'
import { KnowledgeBaseManager } from './components/KnowledgeBaseManager'
import { DatabaseSchemaBrowser } from './components/DatabaseSchemaBrowser'
import { EvaluationWorkbench } from './components/EvaluationWorkbench'

const { Sider } = Layout
const { Text } = Typography

type PageKey = 'assistant' | 'knowledge' | 'database' | 'evaluation' | 'tools' | 'models' | 'prompt'

const PAGE_SUMMARIES: Record<PageKey, { title: string; description: string }> = {
  assistant: {
    title: '峡谷助手',
    description: '随时了解英雄、技能、分路与峡谷故事。',
  },
  tools: {
    title: '能力目录',
    description: '查看模型当前可以调用的工具和参数。',
  },
  knowledge: {
    title: '知识索引',
    description: '管理文档、索引状态和语义检索结果。',
  },
  database: {
    title: '数据库结构',
    description: '浏览当前连接可见的表、字段、索引和外键。',
  },
  evaluation: {
    title: '对话评测',
    description: '审查模型请求、知识检索、工具调用和原始响应。',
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
  const [visitedPages, setVisitedPages] = useState<ReadonlySet<PageKey>>(
    () => new Set<PageKey>(['assistant']),
  )
  const [navExpanded, setNavExpanded] = useState(false)
  const showingAssistant = activePage === 'assistant'
  const pageSummary = PAGE_SUMMARIES[activePage]

  const openPage = (page: PageKey) => {
    setActivePage(page)
    setVisitedPages((current) => {
      if (current.has(page)) return current
      const next = new Set(current)
      next.add(page)
      return next
    })
  }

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
          onClick={({ key }) => openPage(key as PageKey)}
          items={[
            {
              key: 'assistant',
              icon: <MessageOutlined />,
              label: '智能对话',
            },
            {
              key: 'knowledge',
              icon: <DatabaseOutlined />,
              label: '知识库',
            },
            {
              key: 'database',
              icon: <TableOutlined />,
              label: '数据库结构',
            },
            {
              key: 'evaluation',
              icon: <ExperimentOutlined />,
              label: '对话评测',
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
              onClick: ({ key }) => openPage(key as PageKey),
              items: [
                { key: 'assistant', icon: <MessageOutlined />, label: '智能对话' },
                { key: 'knowledge', icon: <DatabaseOutlined />, label: '知识库' },
                { key: 'database', icon: <TableOutlined />, label: '数据库结构' },
                { key: 'evaluation', icon: <ExperimentOutlined />, label: '对话评测' },
                { key: 'tools', icon: <ToolOutlined />, label: '工具目录' },
                { key: 'models', icon: <SettingOutlined />, label: '模型设置' },
                { key: 'prompt', icon: <FileTextOutlined />, label: '提示词设置' },
              ],
            }}
          >
            <Button type="text" icon={<MenuOutlined />} aria-label="切换页面" />
          </Dropdown>
        </header>

        {visitedPages.has('assistant') && (
          <div className={`page-view${showingAssistant ? '' : ' page-view-hidden'}`}>
            <ChatHome />
          </div>
        )}
        {visitedPages.has('models') && (
          <div className={`page-view${activePage === 'models' ? '' : ' page-view-hidden'}`}>
            <ModelSettings />
          </div>
        )}
        {visitedPages.has('tools') && (
          <div className={`page-view${activePage === 'tools' ? '' : ' page-view-hidden'}`}>
            <ToolCatalog />
          </div>
        )}
        {visitedPages.has('knowledge') && (
          <div className={`page-view${activePage === 'knowledge' ? '' : ' page-view-hidden'}`}>
            <KnowledgeBaseManager />
          </div>
        )}
        {visitedPages.has('database') && (
          <div className={`page-view${activePage === 'database' ? '' : ' page-view-hidden'}`}>
            <DatabaseSchemaBrowser />
          </div>
        )}
        {visitedPages.has('evaluation') && (
          <div className={`page-view${activePage === 'evaluation' ? '' : ' page-view-hidden'}`}>
            <EvaluationWorkbench />
          </div>
        )}
        {visitedPages.has('prompt') && (
          <div className={`page-view${activePage === 'prompt' ? '' : ' page-view-hidden'}`}>
            <PromptSettings />
          </div>
        )}
      </Layout>
    </Layout>
  )
}
