package com.example.lesson01.agent.mcp;

import jakarta.validation.constraints.NotNull;

public record UpdateMcpServerStatusRequest(
        @NotNull(message = "MCP 服务状态不能为空")
        Boolean enabled
) {
}
