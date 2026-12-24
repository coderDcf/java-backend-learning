package com.example.lesson01.agent.history;

import com.example.lesson01.agent.TokenUsageDetails;
import com.example.lesson01.agent.ReasoningTraceDetails;
import com.example.lesson01.evaluation.EvaluationTraceContext;
import com.example.lesson01.evaluation.EvaluationTraceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@SpringBootTest
class ChatHistoryServiceTest {
    @Autowired
    private ChatHistoryService chatHistoryService;

    @Autowired
    private EvaluationTraceService evaluationTraceService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldRejectSessionIdOwnedByAnotherUser() {
        String uniqueId = UUID.randomUUID().toString();
        String sessionId = "session-owner-" + uniqueId;
        chatHistoryService.startTurn(1L, 1L, sessionId, "task-owner-" + uniqueId, "管理员会话");
        long regularUserId = jdbcTemplate.queryForObject(
                "SELECT id FROM app_user WHERE role = 'USER' ORDER BY id LIMIT 1",
                Long.class
        );

        assertThatThrownBy(() -> chatHistoryService.startTurn(
                regularUserId,
                1L,
                sessionId,
                "task-other-user-" + uniqueId,
                "不应写入其他用户的会话"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("会话不属于当前用户或 Agent");
    }

    @Test
    void shouldKeepFullHistoryButLimitPromptToRecentCompleteTurns() {
        String uniqueId = UUID.randomUUID().toString();
        String sessionId = "session-" + uniqueId;

        for (int turn = 1; turn <= 5; turn++) {
            String taskId = "task-" + turn + "-" + uniqueId;
            chatHistoryService.startTurn(1L, 1L, sessionId, taskId, "user-" + turn);
            chatHistoryService.saveAssistantMessage(1L, 1L, sessionId, taskId, "assistant-" + turn);
        }

        chatHistoryService.startTurn(1L, 1L, sessionId, "task-6-" + uniqueId, "user-6");

        List<ChatPromptMessage> promptMessages = chatHistoryService.getPromptMessages(1L, 1L, sessionId);

        assertThat(chatHistoryService.getMessages(1L, 1L, sessionId)).hasSize(11);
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

        chatHistoryService.startTurn(1L, 1L, sessionId, taskId, "解释一下依赖注入");
        chatHistoryService.saveAssistantMessage(
                1L,
                1L,
                sessionId,
                taskId,
                "依赖注入是一种设计模式。",
                usage,
                reasoning
        );

        StoredChatMessage assistantMessage = chatHistoryService.getMessages(1L, 1L, sessionId).getLast();
        assertThat(assistantMessage.role()).isEqualTo("ASSISTANT");
        assertThat(assistantMessage.usage()).isEqualTo(usage);
        assertThat(assistantMessage.reasoning()).isEqualTo(reasoning);
    }

    @Test
    void shouldDeleteEvaluationRunAndEventsWithConversation() {
        String uniqueId = UUID.randomUUID().toString();
        String sessionId = "session-delete-evaluation-" + uniqueId;
        String taskId = "task-delete-evaluation-" + uniqueId;
        chatHistoryService.startTurn(1L, 1L, sessionId, taskId, "需要评测的问题");

        EvaluationTraceContext trace = evaluationTraceService.start(
                1L,
                sessionId,
                taskId,
                "stub",
                "stub-model",
                "需要评测的问题"
        );
        evaluationTraceService.complete(trace, "评测回答", new TokenUsageDetails(10, 5, 15));

        Long runId = jdbcTemplate.queryForObject(
                "SELECT id FROM evaluation_run WHERE agent_id = ? AND session_id = ?",
                Long.class,
                1L,
                sessionId
        );
        assertThat(runId).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM evaluation_event WHERE run_id = ?",
                Integer.class,
                runId
        )).isPositive();

        assertThat(chatHistoryService.deleteConversation(1L, 1L, sessionId)).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM evaluation_run WHERE agent_id = ? AND session_id = ?",
                Integer.class,
                1L,
                sessionId
        )).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM evaluation_event WHERE run_id = ?",
                Integer.class,
                runId
        )).isZero();
    }
}
