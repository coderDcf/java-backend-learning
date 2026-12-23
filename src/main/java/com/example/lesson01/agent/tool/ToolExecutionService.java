package com.example.lesson01.agent.tool;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class ToolExecutionService {
    private final JdbcTemplate jdbcTemplate;

    public ToolExecutionService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public ToolExecutionDetails start(
            long agentId,
            String sessionId,
            String taskId,
            String toolName,
            String requestJson,
            String sourceType
    ) {
        ExecutionTarget target = findExecutionTarget(agentId, sessionId, taskId);
        LocalDateTime startedAt = LocalDateTime.now();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    """
                    INSERT INTO tool_execution (
                        conversation_id, message_id, tool_name, source_type,
                        request_json, status, created_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    new String[]{"id"}
            );
            statement.setLong(1, target.conversationId());
            statement.setLong(2, target.messageId());
            statement.setString(3, toolName);
            statement.setString(4, sourceType);
            statement.setString(5, requestJson);
            statement.setString(6, "RUNNING");
            statement.setTimestamp(7, Timestamp.valueOf(startedAt));
            return statement;
        }, keyHolder);

        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("工具执行记录创建后缺少 ID");
        }
        return ToolExecutionDetails.started(key.longValue(), toolName, sourceType, requestJson, startedAt);
    }

    public ToolExecutionDetails complete(
            ToolExecutionDetails execution,
            String responseJson,
            long durationMs
    ) {
        update(execution.id(), "SUCCESS", responseJson, durationMs);
        return execution.completed(responseJson, durationMs);
    }

    public ToolExecutionDetails fail(
            ToolExecutionDetails execution,
            Throwable error,
            long durationMs
    ) {
        String message = error.getMessage() == null
                ? error.getClass().getSimpleName()
                : error.getMessage();
        update(execution.id(), "FAILED", message, durationMs);
        return execution.failed(message, durationMs);
    }

    private ExecutionTarget findExecutionTarget(long agentId, String sessionId, String taskId) {
        List<ExecutionTarget> targets = jdbcTemplate.query(
                """
                SELECT c.id AS conversation_id, m.id AS message_id
                FROM conversation c
                JOIN chat_message m ON m.conversation_id = c.id
                WHERE c.agent_id = ? AND c.session_id = ? AND m.task_id = ? AND m.role = 'USER'
                """,
                (resultSet, rowNumber) -> new ExecutionTarget(
                        resultSet.getLong("conversation_id"),
                        resultSet.getLong("message_id")
                ),
                agentId,
                sessionId,
                taskId
        );
        if (targets.isEmpty()) {
            throw new IllegalStateException("找不到工具调用对应的用户消息");
        }
        return targets.getFirst();
    }

    private void update(String executionId, String status, String responseJson, long durationMs) {
        int updated = jdbcTemplate.update(
                """
                UPDATE tool_execution
                SET status = ?, response_json = ?, duration_ms = ?
                WHERE id = ?
                """,
                status,
                responseJson,
                durationMs,
                executionId
        );
        if (updated != 1) {
            throw new IllegalStateException("工具执行记录不存在: " + executionId);
        }
    }

    private record ExecutionTarget(long conversationId, long messageId) {
    }
}
