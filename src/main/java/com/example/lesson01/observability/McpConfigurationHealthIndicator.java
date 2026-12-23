package com.example.lesson01.observability;

import com.example.lesson01.agent.mcp.McpServerDetails;
import com.example.lesson01.agent.mcp.McpServerService;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import java.util.List;

@Component("mcpConfiguration")
public class McpConfigurationHealthIndicator implements HealthIndicator {
    private final McpServerService service;

    public McpConfigurationHealthIndicator(McpServerService service) {
        this.service = service;
    }

    @Override
    public Health health() {
        List<McpServerDetails> enabled = service.list().stream()
                .filter(McpServerDetails::enabled)
                .toList();
        List<String> missingCredentials = enabled.stream()
                .filter(server -> !server.configured())
                .map(McpServerDetails::key)
                .toList();
        if (!missingCredentials.isEmpty()) {
            return Health.down()
                    .withDetail("enabledServers", enabled.size())
                    .withDetail("missingCredentials", missingCredentials)
                    .build();
        }
        return Health.up().withDetail("enabledServers", enabled.size()).build();
    }
}
