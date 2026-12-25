import { lazy, Suspense, useState, type ReactNode } from 'react'
import { Button, Dropdown, Layout, Menu, Spin, Tooltip, Typography } from 'antd'
import {
  AuditOutlined,
  BookOutlined,
  ApiOutlined,
  DatabaseOutlined,
  ExperimentOutlined,
  LeftOutlined,
  LogoutOutlined,
  MenuOutlined,
  MessageOutlined,
  RobotOutlined,
  RightOutlined,
  TableOutlined,
  ToolOutlined,
  UserOutlined,
} from '@ant-design/icons'
import { AgentWorkspaceProvider } from './contexts/AgentWorkspaceContext'
import { useAuth } from './contexts/AuthContext'

const ChatHome = lazy(() => import('./components/ChatHome')
  .then((module) => ({ default: module.ChatHome })))
const ToolCatalog = lazy(() => import('./components/ToolCatalog')
  .then((module) => ({ default: module.ToolCatalog })))
const KnowledgeBaseManager = lazy(() => import('./components/KnowledgeBaseManager')
  .then((module) => ({ default: module.KnowledgeBaseManager })))
const DatabaseSchemaBrowser = lazy(() => import('./components/DatabaseSchemaBrowser')
  .then((module) => ({ default: module.DatabaseSchemaBrowser })))
const EvaluationWorkbench = lazy(() => import('./components/EvaluationWorkbench')
  .then((module) => ({ default: module.EvaluationWorkbench })))
const AgentManagement = lazy(() => import('./components/AgentManagement')
  .then((module) => ({ default: module.AgentManagement })))
const SkillManagement = lazy(() => import('./components/SkillManagement')
  .then((module) => ({ default: module.SkillManagement })))
const McpServerManagement = lazy(() => import('./components/McpServerManagement')
  .then((module) => ({ default: module.McpServerManagement })))
const QualityEvaluationWorkbench = lazy(() => import('./components/QualityEvaluationWorkbench')
  .then((module) => ({ default: module.QualityEvaluationWorkbench })))
const LoginScreen = lazy(() => import('./components/LoginScreen')
  .then((module) => ({ default: module.LoginScreen })))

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
  const { user } = useAuth()
  if (!user) {
    return (
      <Suspense fallback={<PageLoading fullscreen />}>
        <LoginScreen />
      </Suspense>
    )
  }
  return (
    <AgentWorkspaceProvider>
      <Workbench />
    </AgentWorkspaceProvider>
  )
}

function PageLoading({ fullscreen = false }: { fullscreen?: boolean }) {
  return (
    <div className={`page-loading${fullscreen ? ' page-loading-fullscreen' : ''}`} role="status">
      <Spin size="large" />
    </div>
  )
}

function DeferredPage({ children }: { children: ReactNode }) {
  return <Suspense fallback={<PageLoading />}>{children}</Suspense>
}

function Workbench() {
  const { user, isAdmin, logout } = useAuth()
  const [activePage, setActivePage] = useState<PageKey>('assistant')
  const [visitedPages, setVisitedPages] = useState<ReadonlySet<PageKey>>(
    () => new Set<PageKey>(['assistant']),
  )
  const [navExpanded, setNavExpanded] = useState(false)
  const showingAssistant = activePage === 'assistant'
  const pageSummary = PAGE_SUMMARIES[activePage]
  const sessionMenu = {
    items: [
      {
        key: 'identity',
        label: `${user?.displayName} · ${isAdmin ? '管理员' : '只读成员'}`,
        disabled: true,
      },
      { type: 'divider' as const },
      { key: 'logout', icon: <LogoutOutlined />, label: '退出登录' },
    ],
    onClick: ({ key }: { key: string }) => {
      if (key === 'logout') void logout()
    },
  }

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
            ...(isAdmin ? [{
              key: 'evaluation',
              icon: <ExperimentOutlined />,
              label: '运行追踪',
            }] : []),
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

        <Dropdown trigger={['click']} menu={sessionMenu} placement="topRight">
          <button className="sidebar-session" type="button" aria-label="账号菜单">
            <span className="sidebar-session-icon"><UserOutlined /></span>
            {navExpanded && (
              <span className="sidebar-session-copy">
                <strong>{user?.displayName}</strong>
                <span>{isAdmin ? '管理员' : '只读成员'}</span>
              </span>
            )}
          </button>
        </Dropdown>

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
          <div className="mobile-nav-actions">
            <Dropdown trigger={['click']} menu={sessionMenu}>
              <Button type="text" icon={<UserOutlined />} aria-label="账号菜单" />
            </Dropdown>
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
                ...(isAdmin
                  ? [{ key: 'evaluation', icon: <ExperimentOutlined />, label: '运行追踪' }]
                  : []),
                { key: 'database', icon: <TableOutlined />, label: '数据库结构' },
              ],
              }}
            >
              <Button type="text" icon={<MenuOutlined />} aria-label="切换页面" />
            </Dropdown>
          </div>
        </header>

        {visitedPages.has('assistant') && (
          <div className={`page-view${showingAssistant ? '' : ' page-view-hidden'}`}>
            <DeferredPage><ChatHome /></DeferredPage>
          </div>
        )}
        {visitedPages.has('agents') && (
          <div className={`page-view${activePage === 'agents' ? '' : ' page-view-hidden'}`}>
            <DeferredPage><AgentManagement readOnly={!isAdmin} /></DeferredPage>
          </div>
        )}
        {visitedPages.has('skills') && (
          <div className={`page-view${activePage === 'skills' ? '' : ' page-view-hidden'}`}>
            <DeferredPage><SkillManagement readOnly={!isAdmin} /></DeferredPage>
          </div>
        )}
        {visitedPages.has('mcp') && (
          <div className={`page-view${activePage === 'mcp' ? '' : ' page-view-hidden'}`}>
            <DeferredPage><McpServerManagement readOnly={!isAdmin} /></DeferredPage>
          </div>
        )}
        {visitedPages.has('tools') && (
          <div className={`page-view${activePage === 'tools' ? '' : ' page-view-hidden'}`}>
            <DeferredPage><ToolCatalog /></DeferredPage>
          </div>
        )}
        {visitedPages.has('knowledge') && (
          <div className={`page-view${activePage === 'knowledge' ? '' : ' page-view-hidden'}`}>
            <DeferredPage><KnowledgeBaseManager readOnly={!isAdmin} /></DeferredPage>
          </div>
        )}
        {visitedPages.has('database') && (
          <div className={`page-view${activePage === 'database' ? '' : ' page-view-hidden'}`}>
            <DeferredPage><DatabaseSchemaBrowser /></DeferredPage>
          </div>
        )}
        {visitedPages.has('evaluation') && (
          <div className={`page-view${activePage === 'evaluation' ? '' : ' page-view-hidden'}`}>
            <DeferredPage><EvaluationWorkbench /></DeferredPage>
          </div>
        )}
        {visitedPages.has('quality') && (
          <div className={`page-view${activePage === 'quality' ? '' : ' page-view-hidden'}`}>
            <DeferredPage><QualityEvaluationWorkbench readOnly={!isAdmin} /></DeferredPage>
          </div>
        )}
      </Layout>
    </Layout>
  )
}
