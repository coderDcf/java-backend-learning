package com.example.lesson01.agent.tool;

import org.springframework.ai.chat.model.ToolContext;

import java.util.function.Consumer;

public record ToolRunContext(
        long agentId,
        String sessionId,
        String taskId,
        Consumer<ToolCallEvent> eventPublisher
) {
    public static final String CONTEXT_KEY = ToolRunContext.class.getName();

    public static ToolRunContext from(ToolContext toolContext) {
        if (toolContext == null) {
            throw new IllegalStateException("工具调用缺少运行上下文");
        }
        Object value = toolContext.getContext().get(CONTEXT_KEY);
        if (value instanceof ToolRunContext runContext) {
            return runContext;
        }
        throw new IllegalStateException("工具调用缺少会话信息");
    }

    public void publish(ToolCallEvent event) {
        eventPublisher.accept(event);
    }
}
