package com.example.lesson01.agent.mcp;

import com.example.lesson01.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.List;

@RestController
@RequestMapping("/api/mcp-servers")
public class McpServerController {
    private final McpServerService service;

    public McpServerController(McpServerService service) {
        this.service = service;
    }

    @GetMapping(params = "!serverId")
    public ApiResponse<List<McpServerDetails>> list() {
        return ApiResponse.success(HttpStatus.OK, "查询成功", service.list());
    }

    @GetMapping(params = "serverId")
    public ApiResponse<McpServerDetails> get(@RequestParam long serverId) {
        return ApiResponse.success(HttpStatus.OK, "查询成功", service.get(serverId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<McpServerDetails> create(@Valid @RequestBody McpServerRequest request) {
        return ApiResponse.success(HttpStatus.CREATED, "MCP 服务已创建", service.create(request));
    }

    @PutMapping
    public ApiResponse<McpServerDetails> update(
            @RequestParam long serverId,
            @Valid @RequestBody McpServerRequest request
    ) {
        return ApiResponse.success(HttpStatus.OK, "MCP 服务已更新", service.update(serverId, request));
    }

    @PatchMapping("/status")
    public ApiResponse<McpServerDetails> updateStatus(
            @RequestParam long serverId,
            @Valid @RequestBody UpdateMcpServerStatusRequest request
    ) {
        McpServerDetails server = service.updateStatus(serverId, request.enabled());
        return ApiResponse.success(
                HttpStatus.OK,
                server.enabled() ? "MCP 服务已启用" : "MCP 服务已停用",
                server
        );
    }

    @PostMapping("/test")
    public ApiResponse<McpConnectionTestResult> test(@RequestParam long serverId) {
        return ApiResponse.success(HttpStatus.OK, "MCP 连接成功", service.test(serverId));
    }

    @PostMapping("/tools/call")
    public ApiResponse<McpToolCallResult> callTool(
            @RequestParam long serverId,
            @Valid @RequestBody McpToolCallRequest request
    ) {
        McpToolCallResult result = service.callTool(serverId, request);
        return ApiResponse.success(
                HttpStatus.OK,
                result.error() ? "MCP 工具返回错误" : "MCP 工具调用成功",
                result
        );
    }

    @DeleteMapping
    public ApiResponse<Void> delete(@RequestParam long serverId) {
        service.delete(serverId);
        return ApiResponse.success(HttpStatus.OK, "MCP 服务已删除");
    }
}
