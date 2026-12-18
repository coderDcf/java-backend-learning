package com.example.lesson01.agent.history;

import java.time.LocalDateTime;

public record ConversationSummary(
        String sessionId,
        String title,
        String lastMessage,
        int messageCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
