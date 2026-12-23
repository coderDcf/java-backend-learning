package com.example.lesson01.agent.runtime;

import java.util.List;
import com.example.lesson01.agent.skill.SkillRuntimeConfig;

public record AgentRuntimeConfig(
        long id,
        String slug,
        String name,
        String systemPrompt,
        String modelName,
        int ragContextTokenBudget,
        List<Long> knowledgeBaseIds,
        List<String> toolNames,
        List<String> mcpServerKeys,
        List<SkillRuntimeConfig> skills
) {
}
