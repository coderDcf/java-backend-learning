package com.example.lesson01.agent.tool;

import com.example.lesson01.agent.mcp.McpServerRegistry;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

@Component
public class AgentToolRegistry {
    private final LocalToolRegistry localToolRegistry;
    private final McpServerRegistry mcpServerRegistry;

    public AgentToolRegistry(LocalToolRegistry localToolRegistry, McpServerRegistry mcpServerRegistry) {
        this.localToolRegistry = localToolRegistry;
        this.mcpServerRegistry = mcpServerRegistry;
    }

    public List<ToolCallback> callbacks(
            Collection<String> localToolNames,
            Collection<String> mcpServerKeys
    ) {
        List<ToolCallback> callbacks = new ArrayList<>(localToolRegistry.callbacks(localToolNames));
        callbacks.addAll(mcpServerRegistry.callbacks(mcpServerKeys));
        return List.copyOf(callbacks);
    }

    public List<ToolDefinitionDetails> definitions(
            Collection<String> localToolNames,
            Collection<String> mcpServerKeys
    ) {
        List<ToolDefinitionDetails> definitions = new ArrayList<>(localToolRegistry.definitions(localToolNames));
        definitions.addAll(mcpServerRegistry.definitions(mcpServerKeys));
        return List.copyOf(definitions);
    }
}
