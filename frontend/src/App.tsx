import { useState } from 'react'
import { Button, Dropdown, Layout, Menu, Tooltip, Typography } from 'antd'
import {
  AuditOutlined,
  BookOutlined,
  ApiOutlined,
  DatabaseOutlined,
  ExperimentOutlined,
  LeftOutlined,
  MenuOutlined,
  MessageOutlined,
  RobotOutlined,
  RightOutlined,
  TableOutlined,
  ToolOutlined,
} from '@ant-design/icons'
import { ChatHome } from './components/ChatHome'
import { ToolCatalog } from './components/ToolCatalog'
import { KnowledgeBaseManager } from './components/KnowledgeBaseManager'
import { DatabaseSchemaBrowser } from './components/DatabaseSchemaBrowser'
import { EvaluationWorkbench } from './components/EvaluationWorkbench'
import { AgentManagement } from './components/AgentManagement'
import { SkillManagement } from './components/SkillManagement'
import { McpServerManagement } from './components/McpServerManagement'
import { QualityEvaluationWorkbench } from './components/QualityEvaluationWorkbench'

const { Sider } = Layout
const { Text } = Typography

type PageKey = 'assistant' | 'agents' | 'skills' | 'mcp' | 'knowledge' | 'database' | 'evaluation' | 'quality' | 'tools'

const PAGE_SUMMARIES: Record<PageKey, { title: string; description: string }> = {
  assistant: {
    title: 'Agent 对话',
    description: '选择已启用的 Agent 并开始任务。',
  },
  agents: {
    title: 'Agent 管理',
    description: '创建并维护 Agent 的模型、提示词和运行状态。',
  },
  skills: {
    title: 'Skill 管理',
    description: '维护可复用的任务指令，并绑定到 Agent。',
  },
  mcp: {
    title: 'MCP 管理',
    description: '配置远程 MCP 服务、鉴权方式和连接状态。',
  },
  tools: {
    title: '工具管理',
    description: '查看当前 Agent 可以调用的工具和参数。',
  },
  knowledge: {
    title: '知识库',
    description: '管理 Agent 使用的文档、索引和检索结果。',
  },
  database: {
    title: '数据库结构',
    description: '浏览当前连接可见的表、字段、索引和外键。',
  },
  evaluation: {
    title: '运行追踪',
    description: '审查 Agent 的模型请求、工具调用和响应结果。',
  },
  quality: {
    title: '质量评测',
    description: '使用版本化测试集和确定性规则执行 Agent 回归评测。',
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
          <span className="brand-mark"><RobotOutlined /></span>
          {navExpanded && <span className="brand-name">Agent 工作台</span>}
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
              label: '对话',
            },
            {
              key: 'agents',
              icon: <RobotOutlined />,
              label: 'Agent 管理',
            },
            {
              key: 'skills',
              icon: <BookOutlined />,
              label: 'Skill 管理',
            },
            {
              key: 'mcp',
              icon: <ApiOutlined />,
              label: 'MCP 管理',
            },
            {
              key: 'knowledge',
              icon: <DatabaseOutlined />,
              label: '知识库',
            },
            {
              key: 'tools',
              icon: <ToolOutlined />,
              label: '工具管理',
            },
            {
              key: 'quality',
              icon: <AuditOutlined />,
              label: '质量评测',
            },
            {
              key: 'evaluation',
              icon: <ExperimentOutlined />,
              label: '运行追踪',
            },
            {
              key: 'database',
              icon: <TableOutlined />,
              label: '数据库结构',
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
            <span className="brand-mark"><RobotOutlined /></span>
            <Text strong>Agent 工作台</Text>
          </div>
          <Dropdown
            trigger={['click']}
            menu={{
              selectedKeys: [activePage],
              onClick: ({ key }) => openPage(key as PageKey),
              items: [
                { key: 'assistant', icon: <MessageOutlined />, label: '对话' },
                { key: 'agents', icon: <RobotOutlined />, label: 'Agent 管理' },
                { key: 'skills', icon: <BookOutlined />, label: 'Skill 管理' },
                { key: 'mcp', icon: <ApiOutlined />, label: 'MCP 管理' },
                { key: 'knowledge', icon: <DatabaseOutlined />, label: '知识库' },
                { key: 'tools', icon: <ToolOutlined />, label: '工具管理' },
                { key: 'quality', icon: <AuditOutlined />, label: '质量评测' },
                { key: 'evaluation', icon: <ExperimentOutlined />, label: '运行追踪' },
                { key: 'database', icon: <TableOutlined />, label: '数据库结构' },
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
        {visitedPages.has('agents') && (
          <div className={`page-view${activePage === 'agents' ? '' : ' page-view-hidden'}`}>
            <AgentManagement />
          </div>
        )}
        {visitedPages.has('skills') && (
          <div className={`page-view${activePage === 'skills' ? '' : ' page-view-hidden'}`}>
            <SkillManagement />
          </div>
        )}
        {visitedPages.has('mcp') && (
          <div className={`page-view${activePage === 'mcp' ? '' : ' page-view-hidden'}`}>
            <McpServerManagement />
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
        {visitedPages.has('quality') && (
          <div className={`page-view${activePage === 'quality' ? '' : ' page-view-hidden'}`}>
            <QualityEvaluationWorkbench />
          </div>
        )}
      </Layout>
    </Layout>
  )
}
