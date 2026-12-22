package com.example.lesson01.agent.skill;

import java.util.List;

public record SkillInvocationBatch(
        long agentId,
        String taskId,
        long startedAtNanos,
        List<Long> skillIds
) {
    public static SkillInvocationBatch empty(long agentId, String taskId) {
        return new SkillInvocationBatch(agentId, taskId, System.nanoTime(), List.of());
    }

    public boolean isEmpty() {
        return skillIds.isEmpty();
    }
}
