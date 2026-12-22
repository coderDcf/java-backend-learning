package com.example.lesson01.agent.history;

import com.example.lesson01.agent.TokenUsageDetails;
import com.example.lesson01.agent.ReasoningTraceDetails;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.UUID;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@SpringBootTest
class ChatHistoryServiceTest {
    @Autowired
    private ChatHistoryService chatHistoryService;

    @Test
    void shouldKeepFullHistoryButLimitPromptToRecentCompleteTurns() {
        String uniqueId = UUID.randomUUID().toString();
        String sessionId = "session-" + uniqueId;

        for (int turn = 1; turn <= 5; turn++) {
            String taskId = "task-" + turn + "-" + uniqueId;
            chatHistoryService.startTurn(1L, sessionId, taskId, "user-" + turn);
            chatHistoryService.saveAssistantMessage(1L, sessionId, taskId, "assistant-" + turn);
        }

        chatHistoryService.startTurn(1L, sessionId, "task-6-" + uniqueId, "user-6");

        List<ChatPromptMessage> promptMessages = chatHistoryService.getPromptMessages(1L, sessionId);

        assertThat(chatHistoryService.getMessages(1L, sessionId)).hasSize(11);
        assertThat(promptMessages)
                .hasSize(9)
                .extracting(ChatPromptMessage::role, ChatPromptMessage::content)
                .containsExactly(
                        tuple("USER", "user-2"),
                        tuple("ASSISTANT", "assistant-2"),
                        tuple("USER", "user-3"),
                        tuple("ASSISTANT", "assistant-3"),
                        tuple("USER", "user-4"),
                        tuple("ASSISTANT", "assistant-4"),
                        tuple("USER", "user-5"),
                        tuple("ASSISTANT", "assistant-5"),
                        tuple("USER", "user-6")
                );
    }

    @Test
    void shouldPersistTokenUsageOnAssistantMessage() {
        String uniqueId = UUID.randomUUID().toString();
        String sessionId = "session-usage-" + uniqueId;
        String taskId = "task-usage-" + uniqueId;
        TokenUsageDetails usage = new TokenUsageDetails(128, 32, 160);
        ReasoningTraceDetails reasoning = new ReasoningTraceDetails(
                "基于当前问题和会话上下文直接组织回答。",
                "先识别问题目标，再组织依赖注入的定义。",
                "qwen3.7-plus",
                850,
                0,
                0,
                List.of()
        );

        chatHistoryService.startTurn(1L, sessionId, taskId, "解释一下依赖注入");
        chatHistoryService.saveAssistantMessage(
                1L,
                sessionId,
                taskId,
                "依赖注入是一种设计模式。",
                usage,
                reasoning
        );

        StoredChatMessage assistantMessage = chatHistoryService.getMessages(1L, sessionId).getLast();
        assertThat(assistantMessage.role()).isEqualTo("ASSISTANT");
        assertThat(assistantMessage.usage()).isEqualTo(usage);
        assertThat(assistantMessage.reasoning()).isEqualTo(reasoning);
    }
}
