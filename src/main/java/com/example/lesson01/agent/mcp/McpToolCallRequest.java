package com.example.lesson01.agent.mcp;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record McpToolCallRequest(
        @NotBlank(message = "MCP 工具名称不能为空")
        @Size(max = 160, message = "MCP 工具名称不能超过 160 个字符")
        String toolName,
        @NotNull(message = "MCP 工具参数不能为空")
        Map<String, Object> arguments
) {
}
