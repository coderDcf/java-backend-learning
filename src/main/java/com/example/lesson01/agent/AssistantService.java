package com.example.lesson01.agent;

import com.example.lesson01.agent.history.ChatPromptMessage;
import com.example.lesson01.agent.runtime.AgentRuntimeConfig;
import com.example.lesson01.evaluation.EvaluationTraceContext;
import reactor.core.publisher.Flux;

import java.util.List;

public interface AssistantService {
    Flux<AssistantReplyEvent> streamReply(
            AgentRuntimeConfig agent,
            String sessionId,
            String taskId,
            List<ChatPromptMessage> messages,
            EvaluationTraceContext trace
    );

    String provider();
}
