import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { getAgents, type AgentDetails } from '../api/agents'

const ACTIVE_AGENT_KEY = 'lol-guide-assistant.agent-id'
const DEFAULT_AGENT_SLUG = 'java-learning-assistant'

interface AgentWorkspaceValue {
  agents: AgentDetails[]
  activeAgents: AgentDetails[]
  selectedAgent: AgentDetails | null
  loading: boolean
  error: string | null
  selectAgent: (agentId: number) => void
  refreshAgents: () => Promise<void>
}

const AgentWorkspaceContext = createContext<AgentWorkspaceValue | null>(null)

export function AgentWorkspaceProvider({ children }: { children: React.ReactNode }) {
  const [agents, setAgents] = useState<AgentDetails[]>([])
  const [selectedAgentId, setSelectedAgentId] = useState<number | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const refreshAgents = useCallback(async () => {
    setError(null)
    try {
      const nextAgents = await getAgents()
      const activeAgents = nextAgents.filter((agent) => agent.active)
      setAgents(nextAgents)
      setSelectedAgentId((current) => {
        if (current !== null && activeAgents.some((agent) => agent.id === current)) return current
        const storedId = Number(sessionStorage.getItem(ACTIVE_AGENT_KEY))
        const next = activeAgents.find((agent) => agent.id === storedId)
          ?? activeAgents.find((agent) => agent.slug === DEFAULT_AGENT_SLUG)
          ?? activeAgents[0]
          ?? null
        if (next) sessionStorage.setItem(ACTIVE_AGENT_KEY, String(next.id))
        else sessionStorage.removeItem(ACTIVE_AGENT_KEY)
        return next?.id ?? null
      })
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : 'Agent 列表加载失败')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void refreshAgents()
  }, [refreshAgents])

  const selectAgent = useCallback((agentId: number) => {
    const agent = agents.find((item) => item.id === agentId && item.active)
    if (!agent) return
    sessionStorage.setItem(ACTIVE_AGENT_KEY, String(agent.id))
    setSelectedAgentId(agent.id)
  }, [agents])

  const value = useMemo<AgentWorkspaceValue>(() => {
    const activeAgents = agents.filter((agent) => agent.active)
    return {
      agents,
      activeAgents,
      selectedAgent: activeAgents.find((agent) => agent.id === selectedAgentId) ?? null,
      loading,
      error,
      selectAgent,
      refreshAgents,
    }
  }, [agents, error, loading, refreshAgents, selectAgent, selectedAgentId])

  return <AgentWorkspaceContext.Provider value={value}>{children}</AgentWorkspaceContext.Provider>
}

export function useAgentWorkspace(): AgentWorkspaceValue {
  const context = useContext(AgentWorkspaceContext)
  if (!context) throw new Error('useAgentWorkspace 必须在 AgentWorkspaceProvider 中使用')
  return context
}
