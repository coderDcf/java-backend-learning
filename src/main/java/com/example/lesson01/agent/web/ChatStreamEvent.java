package com.example.lesson01.agent.web;

import com.example.lesson01.agent.TokenUsageDetails;
import com.example.lesson01.agent.ReasoningTraceDetails;
import com.example.lesson01.agent.KnowledgeTraceDetails;
import com.example.lesson01.agent.tool.ToolExecutionDetails;
import com.example.lesson01.knowledge.KnowledgeSearchResult;

public record ChatStreamEvent(
        String type,
        String content,
        String sessionId,
        String taskId,
        ToolExecutionDetails tool,
        TokenUsageDetails usage,
        KnowledgeSearchResult citation,
        KnowledgeTraceDetails knowledge,
        ReasoningTraceDetails reasoning
) {
    public static ChatStreamEvent delta(String content, String sessionId, String taskId) {
        return new ChatStreamEvent("message.delta", content, sessionId, taskId, null, null, null, null, null);
    }

    public static ChatStreamEvent reasoningDelta(String content, String sessionId, String taskId) {
        return new ChatStreamEvent(
                "message.reasoning.delta",
                content,
                sessionId,
                taskId,
                null,
                null,
                null,
                null,
                null
        );
    }

    public static ChatStreamEvent usage(
            TokenUsageDetails usage,
            String sessionId,
            String taskId
    ) {
        return new ChatStreamEvent("message.usage", "", sessionId, taskId, null, usage, null, null, null);
    }

    public static ChatStreamEvent completed(String sessionId, String taskId) {
        return new ChatStreamEvent("message.completed", "", sessionId, taskId, null, null, null, null, null);
    }

    public static ChatStreamEvent error(String message, String sessionId, String taskId) {
        return new ChatStreamEvent("error", message, sessionId, taskId, null, null, null, null, null);
    }

    public static ChatStreamEvent tool(
            String type,
            ToolExecutionDetails tool,
            String sessionId,
            String taskId
    ) {
        return new ChatStreamEvent(type, "", sessionId, taskId, tool, null, null, null, null);
    }

    public static ChatStreamEvent citation(
            KnowledgeSearchResult citation,
            String sessionId,
            String taskId
    ) {
        return new ChatStreamEvent("citation", "", sessionId, taskId, null, null, citation, null, null);
    }

    public static ChatStreamEvent knowledge(
            String type,
            KnowledgeTraceDetails knowledge,
            String sessionId,
            String taskId
    ) {
        return new ChatStreamEvent(type, "", sessionId, taskId, null, null, null, knowledge, null);
    }

    public static ChatStreamEvent reasoning(
            ReasoningTraceDetails reasoning,
            String sessionId,
            String taskId
    ) {
        return new ChatStreamEvent(
                "message.reasoning", "", sessionId, taskId,
                null, null, null, null, reasoning
        );
    }
}
