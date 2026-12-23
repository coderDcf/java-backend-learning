package com.example.lesson01.agent.tool;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

import java.util.concurrent.TimeUnit;

public class AuditedToolCallback implements ToolCallback {
    private final ToolCallback delegate;
    private final ToolExecutionService toolExecutionService;
    private final String sourceType;

    public AuditedToolCallback(ToolCallback delegate, ToolExecutionService toolExecutionService) {
        this(delegate, toolExecutionService, "LOCAL");
    }

    public AuditedToolCallback(
            ToolCallback delegate,
            ToolExecutionService toolExecutionService,
            String sourceType
    ) {
        this.delegate = delegate;
        this.toolExecutionService = toolExecutionService;
        this.sourceType = sourceType;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        return delegate.call(toolInput);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        ToolRunContext runContext = ToolRunContext.from(toolContext);
        String toolName = getToolDefinition().name();
        long startedAt = System.nanoTime();
        ToolExecutionDetails execution = toolExecutionService.start(
                runContext.agentId(),
                runContext.sessionId(),
                runContext.taskId(),
                toolName,
                toolInput,
                sourceType
        );
        runContext.publish(new ToolCallEvent(ToolCallEvent.Type.STARTED, execution));

        try {
            String result = delegate.call(toolInput, toolContext);
            ToolExecutionDetails completed = toolExecutionService.complete(
                    execution,
                    result,
                    elapsedMillis(startedAt)
            );
            runContext.publish(new ToolCallEvent(ToolCallEvent.Type.COMPLETED, completed));
            return result;
        }
        catch (RuntimeException error) {
            ToolExecutionDetails failed = toolExecutionService.fail(
                    execution,
                    error,
                    elapsedMillis(startedAt)
            );
            runContext.publish(new ToolCallEvent(ToolCallEvent.Type.FAILED, failed));
            throw error;
        }
    }

    private long elapsedMillis(long startedAt) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }
}
