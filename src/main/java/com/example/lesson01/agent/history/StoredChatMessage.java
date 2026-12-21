package com.example.lesson01.agent.history;

import com.example.lesson01.agent.TokenUsageDetails;
import com.example.lesson01.agent.ReasoningTraceDetails;
import com.example.lesson01.agent.tool.ToolExecutionDetails;
import com.example.lesson01.knowledge.KnowledgeSearchResult;

import java.time.LocalDateTime;
import java.util.List;

public record StoredChatMessage(
        long id,
        String sessionId,
        String taskId,
        String role,
        String content,
        LocalDateTime createdAt,
        TokenUsageDetails usage,
        List<ToolExecutionDetails> tools,
        List<KnowledgeSearchResult> citations,
        ReasoningTraceDetails reasoning
) {
}
