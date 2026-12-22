package com.example.lesson01.agent.tool;

import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;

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

    public List<ToolCallback> callbacks(Collection<String> allowedToolNames) {
        Set<String> allowed = Set.copyOf(allowedToolNames);
        return callbacks.stream()
                .filter(callback -> allowed.contains(callback.getToolDefinition().name()))
                .toList();
    }

    public List<ToolDefinitionDetails> definitions() {
        return definitions(callbacks);
    }

    public List<ToolDefinitionDetails> definitions(Collection<String> allowedToolNames) {
        return definitions(callbacks(allowedToolNames));
    }

    private List<ToolDefinitionDetails> definitions(List<ToolCallback> selectedCallbacks) {
        return selectedCallbacks.stream()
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
