package com.example.lesson01.agent.management;

import java.time.LocalDateTime;
import java.util.List;

public record AgentDetails(
        long id,
        String slug,
        String name,
        String description,
        String systemPrompt,
        String modelName,
        int ragContextTokenBudget,
        List<Long> knowledgeBaseIds,
        List<String> toolNames,
        List<String> mcpServerKeys,
        List<Long> skillIds,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
