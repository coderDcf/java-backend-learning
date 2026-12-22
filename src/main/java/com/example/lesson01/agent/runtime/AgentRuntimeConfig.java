package com.example.lesson01.agent.runtime;

public record AgentRuntimeConfig(
        long id,
        String slug,
        String name,
        String systemPrompt,
        String modelName
) {
}
