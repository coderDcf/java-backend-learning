package com.example.lesson01.agent.mcp;

import com.example.lesson01.web.ApiNotFoundException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.List;
import java.util.Locale;

@Service
public class McpServerService {
    private final McpServerRepository repository;
    private final McpServerRegistry registry;

    public McpServerService(
            McpServerRepository repository,
            McpServerRegistry registry
    ) {
        this.repository = repository;
        this.registry = registry;
    }

    public List<McpServerDetails> list() {
        return repository.findAll().stream().map(this::toDetails).toList();
    }

    public McpServerDetails get(long id) {
        return toDetails(requireConfig(id));
    }

    @Transactional
    public McpServerDetails create(McpServerRequest request) {
        String key = request.key().strip();
        if (repository.keyExists(key)) {
            throw new IllegalArgumentException("MCP 服务标识已存在: " + key);
        }
        NormalizedRequest normalized = normalize(request);
        try {
            long id = repository.insert(
                    key,
                    normalized.name(),
                    normalized.endpoint(),
                    normalized.transport(),
                    normalized.authType(),
                    normalized.credentialRef(),
                    request.enabled()
            );
            return get(id);
        }
        catch (DuplicateKeyException exception) {
            throw new IllegalArgumentException("MCP 服务标识已存在: " + key);
        }
    }

    @Transactional
    public McpServerDetails update(long id, McpServerRequest request) {
        McpServerConfig existing = requireConfig(id);
        if (!existing.key().equals(request.key().strip())) {
            throw new IllegalArgumentException("MCP 服务标识创建后不能修改");
        }
        NormalizedRequest normalized = normalize(request);
        repository.update(
                id,
                normalized.name(),
                normalized.endpoint(),
                normalized.transport(),
                normalized.authType(),
                normalized.credentialRef(),
                request.enabled()
        );
        registry.invalidate(existing.key());
        return get(id);
    }

    @Transactional
    public McpServerDetails updateStatus(long id, boolean enabled) {
        McpServerConfig existing = requireConfig(id);
        repository.updateStatus(id, enabled);
        registry.invalidate(existing.key());
        return get(id);
    }

    @Transactional
    public void delete(long id) {
        McpServerConfig existing = requireConfig(id);
        if (existing.agentCount() > 0) {
            throw new IllegalStateException("MCP 服务已绑定 Agent，请先解除绑定");
        }
        registry.invalidate(existing.key());
        repository.delete(id);
    }

    public McpConnectionTestResult test(long id) {
        McpServerConfig server = requireConfig(id);
        if (!server.enabled()) {
            throw new IllegalStateException("MCP 服务已停用，不能测试连接");
        }
        return registry.test(server.key());
    }

    public McpToolCallResult callTool(long id, McpToolCallRequest request) {
        McpServerConfig server = requireConfig(id);
        if (!server.enabled()) {
            throw new IllegalStateException("MCP 服务已停用，不能调用工具");
        }
        return registry.callTool(
                server.key(),
                request.toolName().strip(),
                request.arguments()
        );
    }

    private McpServerConfig requireConfig(long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ApiNotFoundException("MCP 服务不存在: " + id));
    }

    private NormalizedRequest normalize(McpServerRequest request) {
        String endpoint = normalizeEndpoint(request.endpoint());
        String authType = request.authType().strip().toUpperCase(Locale.ROOT);
        String credentialRef = normalizeNullable(request.credentialRef());
        if ("BEARER".equals(authType) && credentialRef == null) {
            throw new IllegalArgumentException("Bearer 鉴权需要填写凭证环境变量名");
        }
        if (credentialRef != null && !credentialRef.matches("[A-Za-z_][A-Za-z0-9_.-]*")) {
            throw new IllegalArgumentException("凭证环境变量名格式不正确");
        }
        if ("NONE".equals(authType)) {
            credentialRef = null;
        }
        return new NormalizedRequest(
                request.name().strip(),
                endpoint,
                request.transport().strip().toUpperCase(Locale.ROOT),
                authType,
                credentialRef
        );
    }

    private String normalizeEndpoint(String value) {
        try {
            URI uri = URI.create(value.strip());
            if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null) {
                throw new IllegalArgumentException("MCP 服务地址必须是有效的 HTTP 或 HTTPS 地址");
            }
            return uri.toString();
        }
        catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("MCP 服务地址必须是有效的 HTTP 或 HTTPS 地址");
        }
    }

    private String normalizeNullable(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private McpServerDetails toDetails(McpServerConfig server) {
        return new McpServerDetails(
                server.id(),
                server.key(),
                server.name(),
                server.endpoint(),
                server.transport(),
                server.authType(),
                server.credentialRef(),
                server.enabled(),
                registry.isConfigured(server),
                server.agentCount(),
                server.createdAt(),
                server.updatedAt()
        );
    }

    private record NormalizedRequest(
            String name,
            String endpoint,
            String transport,
            String authType,
            String credentialRef
    ) {
    }
}
