package com.example.lesson01.agent.mcp;

import com.fasterxml.jackson.databind.JsonNode;

public record McpToolCallResult(
        long serverId,
        String serverName,
        String toolName,
        boolean error,
        JsonNode content,
        JsonNode structuredContent,
        long durationMs
) {
}
