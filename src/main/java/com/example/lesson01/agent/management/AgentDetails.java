package com.example.lesson01.agent.management;

import java.time.LocalDateTime;

public record AgentDetails(
        long id,
        String slug,
        String name,
        String description,
        String systemPrompt,
        String modelName,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
