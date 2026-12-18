package com.example.lesson01.agent;

import com.example.lesson01.agent.history.ChatPromptMessage;
import reactor.core.publisher.Flux;

import java.util.List;

public interface AssistantService {
    Flux<AssistantReplyEvent> streamReply(
            String sessionId,
            String taskId,
            List<ChatPromptMessage> messages
    );

    String provider();
}
