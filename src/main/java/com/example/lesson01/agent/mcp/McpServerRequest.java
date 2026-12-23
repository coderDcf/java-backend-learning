package com.example.lesson01.agent.mcp;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record McpServerRequest(
        @NotBlank(message = "MCP 服务标识不能为空")
        @Size(min = 3, max = 100, message = "MCP 服务标识长度应为 3 到 100 个字符")
        @Pattern(
                regexp = "[a-z0-9]+(?:-[a-z0-9]+)*",
                message = "MCP 服务标识只能包含小写字母、数字和单个连字符"
        )
        String key,
        @NotBlank(message = "MCP 服务名称不能为空")
        @Size(max = 160, message = "MCP 服务名称不能超过 160 个字符")
        String name,
        @NotBlank(message = "MCP 服务地址不能为空")
        @Size(max = 1000, message = "MCP 服务地址不能超过 1000 个字符")
        String endpoint,
        @NotBlank(message = "MCP 传输协议不能为空")
        @Pattern(regexp = "STREAMABLE_HTTP", message = "暂时只支持 Streamable HTTP")
        String transport,
        @NotBlank(message = "MCP 鉴权方式不能为空")
        @Pattern(regexp = "NONE|BEARER", message = "MCP 鉴权方式不正确")
        String authType,
        @Size(max = 120, message = "凭证环境变量名不能超过 120 个字符")
        String credentialRef,
        @NotNull(message = "MCP 服务状态不能为空")
        Boolean enabled
) {
}
