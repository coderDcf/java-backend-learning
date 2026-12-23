package com.example.lesson01.agent.skill;

public record SkillRuntimeConfig(
        long id,
        String key,
        String name,
        String description,
        String instructions,
        int priority,
        java.util.List<String> intentExamples,
        java.util.List<String> requiredToolNames,
        java.util.List<String> requiredMcpServerKeys
) {
}
