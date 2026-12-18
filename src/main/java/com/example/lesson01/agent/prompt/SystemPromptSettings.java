package com.example.lesson01.agent.prompt;

import java.time.LocalDateTime;

public record SystemPromptSettings(
        String systemPrompt,
        LocalDateTime updatedAt
) {
}
