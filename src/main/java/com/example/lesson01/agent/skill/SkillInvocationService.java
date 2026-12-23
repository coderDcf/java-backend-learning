package com.example.lesson01.agent.skill;

import com.example.lesson01.agent.runtime.AgentRuntimeConfig;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.Duration;
import java.util.List;

@Service
public class SkillInvocationService {
    private final JdbcTemplate jdbcTemplate;

    public SkillInvocationService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public boolean activate(
            AgentRuntimeConfig agent,
            SkillRuntimeConfig skill,
            String sessionId,
            String taskId,
            String reason
    ) {
        LocalDateTime startedAt = LocalDateTime.now();
        try {
            jdbcTemplate.update(
                    """
                    INSERT INTO skill_invocation (
                        skill_id, agent_id, session_id, task_id,
                        skill_key, skill_name, model_name, activation_source,
                        activation_reason, status, started_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, 'MODEL_TOOL_CALL', ?, 'RUNNING', ?)
                    """,
                    skill.id(),
                    agent.id(),
                    sessionId,
                    taskId,
                    skill.key(),
                    skill.name(),
                    agent.modelName(),
                    limit(reason == null ? "模型按需激活" : reason, 500),
                    startedAt
            );
            return true;
        }
        catch (DuplicateKeyException ignored) {
            return false;
        }
    }

    @Transactional
    public void complete(long agentId, String taskId) {
        finish(agentId, taskId, "SUCCESS", null);
    }

    @Transactional
    public void fail(long agentId, String taskId, Throwable error) {
        String message = error.getMessage() == null
                ? error.getClass().getSimpleName()
                : error.getMessage();
        finish(agentId, taskId, "FAILED", limit(message, 1000));
    }

    @Transactional
    public void cancel(long agentId, String taskId) {
        finish(agentId, taskId, "CANCELLED", "用户终止回答生成");
    }

    public List<SkillInvocationDetails> list(long skillId) {
        return jdbcTemplate.query(
                """
                SELECT invocation.id, invocation.skill_id, invocation.skill_key,
                       invocation.skill_name, invocation.agent_id, agent.name AS agent_name,
                       invocation.session_id, invocation.task_id, invocation.model_name,
                       invocation.activation_source, invocation.activation_reason,
                       invocation.status, invocation.duration_ms, invocation.error_message,
                       invocation.started_at, invocation.completed_at
                FROM skill_invocation invocation
                JOIN agent_config agent ON agent.id = invocation.agent_id
                WHERE invocation.skill_id = ?
                ORDER BY invocation.started_at DESC, invocation.id DESC
                LIMIT 200
                """,
                (resultSet, rowNumber) -> new SkillInvocationDetails(
                        resultSet.getLong("id"),
                        resultSet.getLong("skill_id"),
                        resultSet.getString("skill_key"),
                        resultSet.getString("skill_name"),
                        resultSet.getLong("agent_id"),
                        resultSet.getString("agent_name"),
                        resultSet.getString("session_id"),
                        resultSet.getString("task_id"),
                        resultSet.getString("model_name"),
                        resultSet.getString("activation_source"),
                        resultSet.getString("activation_reason"),
                        resultSet.getString("status"),
                        resultSet.getObject("duration_ms", Long.class),
                        resultSet.getString("error_message"),
                        toLocalDateTime(resultSet.getTimestamp("started_at")),
                        toLocalDateTime(resultSet.getTimestamp("completed_at"))
                ),
                skillId
        );
    }

    private void finish(long agentId, String taskId, String status, String errorMessage) {
        LocalDateTime completedAt = LocalDateTime.now();
        List<RunningInvocation> invocations = jdbcTemplate.query(
                """
                SELECT id, started_at
                FROM skill_invocation
                WHERE agent_id = ? AND task_id = ? AND status = 'RUNNING'
                """,
                (resultSet, rowNumber) -> new RunningInvocation(
                        resultSet.getLong("id"),
                        toLocalDateTime(resultSet.getTimestamp("started_at"))
                ),
                agentId,
                taskId
        );
        for (RunningInvocation invocation : invocations) {
            long durationMs = Math.max(0, Duration.between(invocation.startedAt(), completedAt).toMillis());
            jdbcTemplate.update(
                    """
                    UPDATE skill_invocation
                    SET status = ?, duration_ms = ?, error_message = ?, completed_at = ?
                    WHERE id = ? AND status = 'RUNNING'
                    """,
                    status,
                    durationMs,
                    errorMessage,
                    completedAt,
                    invocation.id()
            );
        }
    }

    private String limit(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private LocalDateTime toLocalDateTime(java.sql.Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private record RunningInvocation(long id, LocalDateTime startedAt) {
    }
}
