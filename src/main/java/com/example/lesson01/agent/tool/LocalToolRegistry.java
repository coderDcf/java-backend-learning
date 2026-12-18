package com.example.lesson01.agent.tool;

import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

@Component
public class LocalToolRegistry {
    private final List<ToolCallback> callbacks;

    public LocalToolRegistry(LeagueOfLegendsTools leagueOfLegendsTools, ToolExecutionService toolExecutionService) {
        this.callbacks = Arrays.stream(ToolCallbacks.from(leagueOfLegendsTools))
                .map(callback -> new AuditedToolCallback(callback, toolExecutionService))
                .map(ToolCallback.class::cast)
                .toList();
    }

    public List<ToolCallback> callbacks() {
        return callbacks;
    }

    public List<ToolDefinitionDetails> definitions() {
        return callbacks.stream()
                .map(ToolCallback::getToolDefinition)
                .map(definition -> new ToolDefinitionDetails(
                        definition.name(),
                        definition.description(),
                        "LOCAL",
                        definition.inputSchema()
                ))
                .toList();
    }
}
