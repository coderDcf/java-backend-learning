package com.example.lesson01.agent.history;

import com.example.lesson01.agent.TokenUsageDetails;
import com.example.lesson01.agent.tool.ToolExecutionDetails;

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
        List<ToolExecutionDetails> tools
) {
}
