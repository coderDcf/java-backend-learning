package com.example.lesson01.agent.runtime;

import com.example.lesson01.agent.management.AgentDetails;
import com.example.lesson01.agent.management.AgentManagementService;
import com.example.lesson01.agent.skill.SkillService;
import org.springframework.stereotype.Service;

@Service
public class AgentRuntimeService {
    private final AgentManagementService agentManagementService;
    private final SkillService skillService;

    public AgentRuntimeService(
            AgentManagementService agentManagementService,
            SkillService skillService
    ) {
        this.agentManagementService = agentManagementService;
        this.skillService = skillService;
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
                agent.modelName(),
                agent.ragContextTokenBudget(),
                agent.knowledgeBaseIds(),
                agent.toolNames(),
                agent.mcpServerKeys(),
                skillService.activeForAgent(agent.id())
        );
    }
}
