package com.example.lesson01.agent.runtime;

import com.example.lesson01.agent.management.AgentDetails;
import com.example.lesson01.agent.management.AgentManagementService;
import org.springframework.stereotype.Service;

@Service
public class AgentRuntimeService {
    private final AgentManagementService agentManagementService;

    public AgentRuntimeService(AgentManagementService agentManagementService) {
        this.agentManagementService = agentManagementService;
    }

    public AgentRuntimeConfig get(long agentId) {
        return toRuntimeConfig(agentManagementService.get(agentId));
    }

    public AgentRuntimeConfig requireActive(long agentId) {
        AgentDetails agent = agentManagementService.get(agentId);
        if (!agent.active()) {
            throw new IllegalStateException("Agent 已停用，不能发起对话");
        }
        return toRuntimeConfig(agent);
    }

    private AgentRuntimeConfig toRuntimeConfig(AgentDetails agent) {
        return new AgentRuntimeConfig(
                agent.id(),
                agent.slug(),
                agent.name(),
                agent.systemPrompt(),
                agent.modelName()
        );
    }
}
