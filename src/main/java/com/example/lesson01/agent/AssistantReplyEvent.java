package com.example.lesson01.agent;

import com.example.lesson01.agent.tool.ToolExecutionDetails;
import com.example.lesson01.knowledge.KnowledgeSearchResult;

public record AssistantReplyEvent(
        String type,
        String content,
        ToolExecutionDetails tool,
        TokenUsageDetails usage,
        KnowledgeSearchResult citation
) {
    public static AssistantReplyEvent delta(String content) {
        return new AssistantReplyEvent("message.delta", content, null, null, null);
    }

    public static AssistantReplyEvent usage(TokenUsageDetails usage) {
        return new AssistantReplyEvent("message.usage", "", null, usage, null);
    }

    public static AssistantReplyEvent citation(KnowledgeSearchResult citation) {
        return new AssistantReplyEvent("citation", "", null, null, citation);
    }

    public static AssistantReplyEvent toolStarted(ToolExecutionDetails execution) {
        return toolEvent("tool.started", execution);
    }

    public static AssistantReplyEvent toolCompleted(ToolExecutionDetails execution) {
        return toolEvent("tool.completed", execution);
    }

    public static AssistantReplyEvent toolFailed(ToolExecutionDetails execution) {
        return toolEvent("tool.failed", execution);
    }

    private static AssistantReplyEvent toolEvent(String type, ToolExecutionDetails execution) {
        return new AssistantReplyEvent(type, "", execution, null, null);
    }
}
