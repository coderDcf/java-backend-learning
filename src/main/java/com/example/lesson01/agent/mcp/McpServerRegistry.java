package com.example.lesson01.agent.mcp;

import com.example.lesson01.agent.tool.AuditedToolCallback;
import com.example.lesson01.agent.tool.ToolDefinitionDetails;
import com.example.lesson01.agent.tool.ToolExecutionService;
import com.example.lesson01.observability.ExternalCallMetrics;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.WebClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.PreDestroy;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Component
public class McpServerRegistry {
    private final McpServerRepository repository;
    private final ToolExecutionService toolExecutionService;
    private final Environment environment;
    private final ObjectMapper objectMapper;
    private final ExternalCallMetrics externalCallMetrics;
    private final Map<String, Connection> connections = new ConcurrentHashMap<>();

    public McpServerRegistry(
            McpServerRepository repository,
            ToolExecutionService toolExecutionService,
            Environment environment,
            ObjectMapper objectMapper,
            ExternalCallMetrics externalCallMetrics
    ) {
        this.repository = repository;
        this.toolExecutionService = toolExecutionService;
        this.environment = environment;
        this.objectMapper = objectMapper;
        this.externalCallMetrics = externalCallMetrics;
    }

    public void validateServerKeys(Collection<String> serverKeys) {
        List<String> unavailable = serverKeys.stream()
                .filter(key -> repository.findByKey(key).isEmpty())
                .toList();
        if (!unavailable.isEmpty()) {
            throw new IllegalArgumentException("MCP 服务不存在: " + unavailable);
        }
    }

    public List<ToolCallback> callbacks(Collection<String> serverKeys) {
        List<ToolCallback> callbacks = new ArrayList<>();
        for (String serverKey : serverKeys) {
            McpServerConfig server = repository.findByKey(serverKey).orElse(null);
            if (server == null || !server.enabled() || !isConfigured(server)) {
                continue;
            }
            callbacks.addAll(connection(serverKey).callbacks());
        }
        ensureUniqueToolNames(callbacks);
        return List.copyOf(callbacks);
    }

    public List<ToolDefinitionDetails> definitions(Collection<String> serverKeys) {
        return callbacks(serverKeys).stream()
                .map(ToolCallback::getToolDefinition)
                .map(definition -> new ToolDefinitionDetails(
                        definition.name(),
                        definition.description(),
                        "MCP",
                        definition.inputSchema()
                ))
                .toList();
    }

    public boolean isConfigured(McpServerConfig server) {
        return "NONE".equals(server.authType()) || credentialValue(server) != null;
    }

    public McpConnectionTestResult test(String serverKey) {
        invalidate(serverKey);
        Connection connection = connection(serverKey);
        McpSyncClient client = connection.client();
        McpSchema.Implementation implementation = client.getServerInfo();
        McpServerConfig server = repository.findByKey(serverKey).orElseThrow();
        return new McpConnectionTestResult(
                server.id(),
                server.name(),
                implementation == null ? null : implementation.name(),
                implementation == null ? null : implementation.version(),
                client.getCurrentInitializationResult().protocolVersion(),
                definitionsFromCallbacks(connection.callbacks())
        );
    }

    public McpToolCallResult callTool(
            String serverKey,
            String toolName,
            Map<String, Object> arguments
    ) {
        Connection connection = connection(serverKey);
        boolean available = connection.callbacks().stream()
                .anyMatch(callback -> toolName.equals(callback.getToolDefinition().name()));
        if (!available) {
            throw new IllegalArgumentException("MCP 工具不存在: " + toolName);
        }

        long startedAt = System.nanoTime();
        try {
            McpSchema.CallToolResult result = externalCallMetrics.observe(
                    "mcp",
                    "tool.call",
                    () -> connection.client().callTool(
                            new McpSchema.CallToolRequest(toolName, arguments)
                    )
            );
            McpServerConfig server = repository.findByKey(serverKey).orElseThrow();
            JsonNode content = objectMapper.valueToTree(result.content());
            JsonNode structuredContent = result.structuredContent() == null
                    ? null
                    : objectMapper.valueToTree(result.structuredContent());
            return new McpToolCallResult(
                    server.id(),
                    server.name(),
                    toolName,
                    Boolean.TRUE.equals(result.isError()),
                    content,
                    structuredContent,
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
            );
        }
        catch (RuntimeException error) {
            throw new IllegalStateException("MCP 工具调用失败: " + toolName, error);
        }
    }

    public void invalidate(String serverKey) {
        Connection connection = connections.remove(serverKey);
        if (connection != null) {
            connection.client().close();
        }
    }

    private Connection connection(String serverKey) {
        McpServerConfig server = repository.findByKey(serverKey).orElse(null);
        if (server == null || !server.enabled()) {
            throw new IllegalArgumentException("MCP 服务不存在或已停用: " + serverKey);
        }
        if (!isConfigured(server)) {
            throw new IllegalStateException(
                    "MCP 服务缺少凭证环境变量: " + McpServerConfig.DEFAULT_CREDENTIAL_REF
            );
        }
        try {
            return connections.computeIfAbsent(
                    serverKey,
                    ignored -> externalCallMetrics.observe("mcp", "connect", () -> connect(serverKey, server))
            );
        }
        catch (RuntimeException error) {
            throw new IllegalStateException("MCP 服务连接失败: " + server.name(), error);
        }
    }

    private Connection connect(String serverKey, McpServerConfig server) {
        URI endpoint = URI.create(server.endpoint());
        String baseUrl = endpoint.getScheme() + "://" + endpoint.getRawAuthority();
        String path = endpoint.getRawPath();
        if (endpoint.getRawQuery() != null) {
            path += "?" + endpoint.getRawQuery();
        }

        WebClient.Builder webClient = WebClient.builder().baseUrl(baseUrl);
        String credential = credentialValue(server);
        if (credential != null) {
            webClient.defaultHeaders(headers -> headers.setBearerAuth(credential));
        }
        WebClientStreamableHttpTransport transport = WebClientStreamableHttpTransport.builder(webClient)
                .endpoint(path)
                .build();
        McpSyncClient client = McpClient.sync(transport)
                .clientInfo(new McpSchema.Implementation("java-backend-learning-" + serverKey, "1.0"))
                .initializationTimeout(Duration.ofSeconds(20))
                .requestTimeout(Duration.ofSeconds(30))
                .build();
        client.initialize();

        List<ToolCallback> callbacks = List.of(new SyncMcpToolCallbackProvider(client).getToolCallbacks())
                .stream()
                .map(callback -> new AuditedToolCallback(callback, toolExecutionService, "MCP"))
                .map(ToolCallback.class::cast)
                .toList();
        return new Connection(client, callbacks);
    }

    private String credentialValue(McpServerConfig server) {
        if (!"BEARER".equals(server.authType())) {
            return null;
        }
        String value = environment.getProperty(McpServerConfig.DEFAULT_CREDENTIAL_REF);
        return value == null || value.isBlank() ? null : value;
    }

    private List<ToolDefinitionDetails> definitionsFromCallbacks(List<ToolCallback> callbacks) {
        return callbacks.stream()
                .map(ToolCallback::getToolDefinition)
                .map(definition -> new ToolDefinitionDetails(
                        definition.name(),
                        definition.description(),
                        "MCP",
                        definition.inputSchema()
                ))
                .toList();
    }

    private void ensureUniqueToolNames(List<ToolCallback> callbacks) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        callbacks.forEach(callback -> counts.merge(callback.getToolDefinition().name(), 1, Integer::sum));
        List<String> duplicates = counts.entrySet().stream()
                .filter(entry -> entry.getValue() > 1)
                .map(Map.Entry::getKey)
                .toList();
        if (!duplicates.isEmpty()) {
            throw new IllegalStateException("MCP 工具名称冲突: " + duplicates);
        }
    }

    @PreDestroy
    void closeConnections() {
        connections.values().forEach(connection -> connection.client().close());
        connections.clear();
    }

    private record Connection(McpSyncClient client, List<ToolCallback> callbacks) {
    }
}
