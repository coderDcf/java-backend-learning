package com.example.lesson01.agent.skill;

import java.time.LocalDateTime;

public record SkillDetails(
        long id,
        String key,
        String name,
        String description,
        String instructions,
        int priority,
        boolean active,
        int agentCount,
        int invocationCount,
        LocalDateTime lastInvokedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
