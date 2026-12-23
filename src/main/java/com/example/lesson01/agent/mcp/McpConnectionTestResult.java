package com.example.lesson01.agent.mcp;

import com.example.lesson01.agent.tool.ToolDefinitionDetails;

import java.util.List;

public record McpConnectionTestResult(
        long serverId,
        String serverName,
        String implementationName,
        String implementationVersion,
        String protocolVersion,
        List<ToolDefinitionDetails> tools
) {
}
