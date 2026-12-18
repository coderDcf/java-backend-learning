package com.example.lesson01.agent;

import com.example.lesson01.agent.history.ChatPromptMessage;
import reactor.core.publisher.Flux;

import java.util.List;

public interface AssistantService {
    Flux<String> streamReply(List<ChatPromptMessage> messages);

    String provider();
}
