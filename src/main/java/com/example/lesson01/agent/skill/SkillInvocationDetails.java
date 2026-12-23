package com.example.lesson01.agent.skill;

import java.time.LocalDateTime;

public record SkillInvocationDetails(
        long id,
        long skillId,
        String skillKey,
        String skillName,
        long agentId,
        String agentName,
        String sessionId,
        String taskId,
        String modelName,
        String activationSource,
        String activationReason,
        String status,
        Long durationMs,
        String errorMessage,
        LocalDateTime startedAt,
        LocalDateTime completedAt
) {
}
