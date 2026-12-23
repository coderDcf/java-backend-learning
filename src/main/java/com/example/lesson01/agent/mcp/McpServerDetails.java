package com.example.lesson01.agent.mcp;

import java.time.LocalDateTime;

public record McpServerDetails(
        long id,
        String key,
        String name,
        String endpoint,
        String transport,
        String authType,
        String credentialRef,
        boolean enabled,
        boolean configured,
        int agentCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
