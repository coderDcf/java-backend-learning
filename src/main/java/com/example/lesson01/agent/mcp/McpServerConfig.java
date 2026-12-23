package com.example.lesson01.agent.mcp;

import java.time.LocalDateTime;

public record McpServerConfig(
        long id,
        String key,
        String name,
        String endpoint,
        String transport,
        String authType,
        String credentialRef,
        boolean enabled,
        int agentCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static final String DEFAULT_CREDENTIAL_REF = "EMBEDDING_API_KEY";
}
