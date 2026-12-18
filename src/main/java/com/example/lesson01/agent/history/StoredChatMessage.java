package com.example.lesson01.agent.history;

import java.time.LocalDateTime;

public record StoredChatMessage(
        long id,
        String sessionId,
        String taskId,
        String role,
        String content,
        LocalDateTime createdAt
) {
}
