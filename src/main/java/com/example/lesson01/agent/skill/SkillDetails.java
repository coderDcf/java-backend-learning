package com.example.lesson01.agent.skill;

import java.time.LocalDateTime;

public record SkillDetails(
        long id,
        String key,
        String name,
        String description,
        String instructions,
        int priority,
        java.util.List<String> intentExamples,
        java.util.List<String> requiredToolNames,
        java.util.List<String> requiredMcpServerKeys,
        boolean active,
        int agentCount,
        int invocationCount,
        LocalDateTime lastInvokedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
