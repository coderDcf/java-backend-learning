package com.example.lesson01.agent.web;

import com.example.lesson01.agent.TokenUsageDetails;
import com.example.lesson01.agent.tool.ToolExecutionDetails;

public record ChatStreamEvent(
        String type,
        String content,
        String sessionId,
        String taskId,
        ToolExecutionDetails tool,
        TokenUsageDetails usage
) {
    public static ChatStreamEvent delta(String content, String sessionId, String taskId) {
        return new ChatStreamEvent("message.delta", content, sessionId, taskId, null, null);
    }

    public static ChatStreamEvent usage(
            TokenUsageDetails usage,
            String sessionId,
            String taskId
    ) {
        return new ChatStreamEvent("message.usage", "", sessionId, taskId, null, usage);
    }

    public static ChatStreamEvent completed(String sessionId, String taskId) {
        return new ChatStreamEvent("message.completed", "", sessionId, taskId, null, null);
    }

    public static ChatStreamEvent error(String message, String sessionId, String taskId) {
        return new ChatStreamEvent("error", message, sessionId, taskId, null, null);
    }

    public static ChatStreamEvent tool(
            String type,
            ToolExecutionDetails tool,
            String sessionId,
            String taskId
    ) {
        return new ChatStreamEvent(type, "", sessionId, taskId, tool, null);
    }
}
