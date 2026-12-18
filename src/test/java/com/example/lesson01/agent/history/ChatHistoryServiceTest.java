package com.example.lesson01.agent.history;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.UUID;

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
            chatHistoryService.startTurn(sessionId, taskId, "user-" + turn);
            chatHistoryService.saveAssistantMessage(sessionId, taskId, "assistant-" + turn);
        }

        chatHistoryService.startTurn(sessionId, "task-6-" + uniqueId, "user-6");

        List<ChatPromptMessage> promptMessages = chatHistoryService.getPromptMessages(sessionId);

        assertThat(chatHistoryService.getMessages(sessionId)).hasSize(11);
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
}
