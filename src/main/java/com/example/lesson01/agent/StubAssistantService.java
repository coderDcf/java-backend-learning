package com.example.lesson01.agent;

import com.example.lesson01.agent.history.ChatPromptMessage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.List;

@Service
@ConditionalOnProperty(name = "app.ai.provider", havingValue = "stub", matchIfMissing = true)
public class StubAssistantService implements AssistantService {
    @Override
    public Flux<String> streamReply(List<ChatPromptMessage> messages) {
        String message = messages.reversed().stream()
                .filter(item -> "USER".equals(item.role()))
                .map(ChatPromptMessage::content)
                .findFirst()
                .orElse("");
        return Flux.just(
                "本地对话链路已经接通。",
                "你刚才的问题是：“" + message + "”。",
                "当前请求携带了 " + messages.size() + " 条会话消息。"
        );
    }

    @Override
    public String provider() {
        return "stub";
    }
}
