package com.example.lesson01.agent.tool;

import com.example.lesson01.agent.history.ChatHistoryService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class LocalToolRegistryTest {
    @Autowired
    private LocalToolRegistry localToolRegistry;

    @Autowired
    private ChatHistoryService chatHistoryService;

    @Autowired
    private ToolExecutionService toolExecutionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldRegisterLeagueTools() {
        assertThat(localToolRegistry.callbacks())
                .extracting(callback -> callback.getToolDefinition().name())
                .containsExactlyInAnyOrder(
                        "get_league_of_legends_overview",
                        "get_lol_position_guide",
                        "get_lol_match_phase_guide",
                        "explain_lol_term"
                );
    }

    @Test
    void shouldExecuteParameterizedPositionToolThroughSpringAiCallback() {
        ToolCallback callback = localToolRegistry.callbacks().stream()
                .filter(tool -> "get_lol_position_guide".equals(tool.getToolDefinition().name()))
                .findFirst()
                .orElseThrow();

        assertThat(callback.getToolDefinition().inputSchema()).contains("position");
        assertThat(callback.call("{\"position\":\"打野\"}"))
                .contains("打野")
                .contains("规划野怪路线");
    }

    @Test
    void shouldExecuteGameOverviewToolAndPersistAuditRecord() {
        String uniqueId = UUID.randomUUID().toString();
        String sessionId = "session-" + uniqueId;
        String taskId = "task-" + uniqueId;
        chatHistoryService.startTurn(1L, 1L, sessionId, taskId, "英雄联盟怎么玩？");

        List<ToolCallEvent> events = new ArrayList<>();
        ToolRunContext runContext = new ToolRunContext(1L, sessionId, taskId, events::add);
        ToolCallback callback = localToolRegistry.callbacks().stream()
                .filter(tool -> "get_league_of_legends_overview".equals(tool.getToolDefinition().name()))
                .findFirst()
                .orElseThrow();

        String result = callback.call(
                "{}",
                new ToolContext(Map.of(ToolRunContext.CONTEXT_KEY, runContext))
        );

        assertThat(result)
                .contains("召唤师峡谷")
                .contains("水晶枢纽");
        assertThat(events)
                .extracting(ToolCallEvent::type)
                .containsExactly(ToolCallEvent.Type.STARTED, ToolCallEvent.Type.COMPLETED);
        assertThat(events.get(0).execution().id()).isEqualTo(events.get(1).execution().id());
        assertThat(events.get(0).execution().status()).isEqualTo("RUNNING");
        assertThat(events.get(1).execution().status()).isEqualTo("SUCCESS");
        assertThat(events.get(1).execution().request()).isEqualTo("{}");
        assertThat(events.get(1).execution().response()).contains("召唤师峡谷");
        assertThat(events.get(1).execution().durationMs()).isNotNegative();
        assertThat(events.get(1).execution().startedAt()).isNotNull();

        Map<String, Object> auditRecord = jdbcTemplate.queryForMap(
                """
                SELECT te.tool_name, te.source_type, te.status, te.request_json,
                       te.response_json, te.duration_ms, m.task_id
                FROM tool_execution te
                JOIN chat_message m ON m.id = te.message_id
                WHERE te.id = ?
                """,
                events.getFirst().execution().id()
        );
        assertThat(auditRecord)
                .containsEntry("tool_name", "get_league_of_legends_overview")
                .containsEntry("source_type", "LOCAL")
                .containsEntry("status", "SUCCESS")
                .containsEntry("request_json", "{}")
                .containsEntry("task_id", taskId);
        assertThat(auditRecord.get("response_json").toString()).contains("召唤师峡谷");
        assertThat(((Number) auditRecord.get("duration_ms")).longValue()).isNotNegative();

        assertThat(chatHistoryService.deleteConversation(1L, 1L, sessionId)).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM conversation WHERE session_id = ?",
                Integer.class,
                sessionId
        )).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM chat_message WHERE task_id = ?",
                Integer.class,
                taskId
        )).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tool_execution WHERE id = ?",
                Integer.class,
                events.getFirst().execution().id()
        )).isZero();
    }

    @Test
    void shouldPersistMcpSourceType() {
        String uniqueId = UUID.randomUUID().toString();
        String sessionId = "session-" + uniqueId;
        String taskId = "task-" + uniqueId;
        chatHistoryService.startTurn(1L, 1L, sessionId, taskId, "搜索 Spring AI MCP");

        ToolExecutionDetails execution = toolExecutionService.start(
                1L,
                sessionId,
                taskId,
                "bailian_web_search",
                "{\"query\":\"Spring AI MCP\"}",
                "MCP"
        );
        toolExecutionService.complete(execution, "{\"results\":[]}", 12L);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT source_type FROM tool_execution WHERE id = ?",
                String.class,
                execution.id()
        )).isEqualTo("MCP");
        assertThat(chatHistoryService.deleteConversation(1L, 1L, sessionId)).isTrue();
    }
}
