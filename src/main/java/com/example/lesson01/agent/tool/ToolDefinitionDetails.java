package com.example.lesson01.agent.tool;

public record ToolDefinitionDetails(
        String name,
        String description,
        String sourceType,
        String inputSchema
) {
}
