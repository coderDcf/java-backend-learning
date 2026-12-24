package com.example.lesson01.agent.runtime;

import com.example.lesson01.agent.ReasoningTraceDetails;
import com.example.lesson01.agent.history.ChatHistoryService;
import com.example.lesson01.agent.history.ConversationSummary;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class MultiAgentConcurrencyTest {
    private static final int TURNS_PER_AGENT = 12;

    @Autowired
    private AgentRuntimeService agentRuntimeService;

    @Autowired
    private ChatHistoryService chatHistoryService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @RepeatedTest(3)
    void shouldKeepConcurrentAgentTurnsAndRuntimeConfigurationIsolated() throws Exception {
        String token = UUID.randomUUID().toString().substring(0, 8);
        long agentA = insertAgent("concurrent-a-" + token, "并发助手 A", "prompt-a", "qwen3.7-plus");
        long agentB = insertAgent("concurrent-b-" + token, "并发助手 B", "prompt-b", "qwen3.7-max");
        String sessionPrefixA = "concurrent-a-" + token + "-";
        String sessionPrefixB = "concurrent-b-" + token + "-";

        ExecutorService executor = Executors.newFixedThreadPool(TURNS_PER_AGENT * 2);
        CountDownLatch ready = new CountDownLatch(TURNS_PER_AGENT * 2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int index = 0; index < TURNS_PER_AGENT; index++) {
                futures.add(submitTurn(
                        executor,
                        ready,
                        start,
                        agentA,
                        sessionPrefixA + index,
                        "task-a-" + token + "-" + index,
                        "qwen3.7-plus"
                ));
                futures.add(submitTurn(
                        executor,
                        ready,
                        start,
                        agentB,
                        sessionPrefixB + index,
                        "task-b-" + token + "-" + index,
                        "qwen3.7-max"
                ));
            }

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (Future<?> future : futures) {
                future.get(15, TimeUnit.SECONDS);
            }
        }
        finally {
            executor.shutdownNow();
        }

        assertThat(sessionsWithPrefix(agentA, sessionPrefixA)).hasSize(TURNS_PER_AGENT);
        assertThat(sessionsWithPrefix(agentB, sessionPrefixB)).hasSize(TURNS_PER_AGENT);
        assertThat(sessionsWithPrefix(agentA, sessionPrefixB)).isEmpty();
        assertThat(sessionsWithPrefix(agentB, sessionPrefixA)).isEmpty();

        assertThat(chatHistoryService.getMessages(1L, agentA, sessionPrefixA + 0))
                .hasSize(2)
                .allSatisfy(message -> assertThat(message.sessionId()).isEqualTo(sessionPrefixA + 0));
        assertThat(chatHistoryService.getMessages(1L, agentB, sessionPrefixB + 0).getLast().reasoning().model())
                .isEqualTo("qwen3.7-max");
        assertThat(chatHistoryService.getMessages(1L, agentB, sessionPrefixA + 0)).isEmpty();

        assertThatThrownBy(() -> chatHistoryService.startTurn(
                1L,
                agentB,
                sessionPrefixA + 0,
                "task-cross-" + token,
                "不应写入另一个 Agent 的会话"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("会话不属于当前用户或 Agent");
    }

    private Future<?> submitTurn(
            ExecutorService executor,
            CountDownLatch ready,
            CountDownLatch start,
            long agentId,
            String sessionId,
            String taskId,
            String expectedModel
    ) {
        return executor.submit(() -> {
            ready.countDown();
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("并发测试未能同时启动");
            }
            AgentRuntimeConfig config = agentRuntimeService.requireActive(agentId);
            assertThat(config.modelName()).isEqualTo(expectedModel);
            chatHistoryService.startTurn(1L, agentId, sessionId, taskId, "用户消息 " + taskId);
            chatHistoryService.saveAssistantMessage(
                    1L,
                    agentId,
                    sessionId,
                    taskId,
                    "助手回复 " + taskId,
                    null,
                    new ReasoningTraceDetails(
                            "并发隔离验证",
                            "",
                            config.modelName(),
                            1,
                            0,
                            0,
                            List.of()
                    )
            );
            return null;
        });
    }

    private long insertAgent(String slug, String name, String prompt, String model) {
        jdbcTemplate.update(
                """
                INSERT INTO agent_config (slug, name, system_prompt, model_name, active)
                VALUES (?, ?, ?, ?, TRUE)
                """,
                slug,
                name,
                prompt,
                model
        );
        return jdbcTemplate.queryForObject(
                "SELECT id FROM agent_config WHERE slug = ?",
                Long.class,
                slug
        );
    }

    private List<ConversationSummary> sessionsWithPrefix(long agentId, String prefix) {
        return chatHistoryService.listConversations(1L, agentId).stream()
                .filter(session -> session.sessionId().startsWith(prefix))
                .toList();
    }
}
