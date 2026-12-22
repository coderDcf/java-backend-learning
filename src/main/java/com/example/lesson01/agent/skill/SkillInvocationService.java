package com.example.lesson01.agent.skill;

import com.example.lesson01.agent.runtime.AgentRuntimeConfig;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class SkillInvocationService {
    private final JdbcTemplate jdbcTemplate;

    public SkillInvocationService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public SkillInvocationBatch start(
            AgentRuntimeConfig agent,
            String sessionId,
            String taskId
    ) {
        if (agent.skills().isEmpty()) {
            return SkillInvocationBatch.empty(agent.id(), taskId);
        }

        LocalDateTime startedAt = LocalDateTime.now();
        long startedAtNanos = System.nanoTime();
        for (SkillRuntimeConfig skill : agent.skills()) {
            jdbcTemplate.update(
                    """
                    INSERT INTO skill_invocation (
                        skill_id, agent_id, session_id, task_id,
                        skill_key, skill_name, model_name, status, started_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, 'RUNNING', ?)
                    """,
                    skill.id(),
                    agent.id(),
                    sessionId,
                    taskId,
                    skill.key(),
                    skill.name(),
                    agent.modelName(),
                    startedAt
            );
        }
        return new SkillInvocationBatch(
                agent.id(),
                taskId,
                startedAtNanos,
                agent.skills().stream().map(SkillRuntimeConfig::id).toList()
        );
    }

    @Transactional
    public void complete(SkillInvocationBatch batch) {
        finish(batch, "SUCCESS", null);
    }

    @Transactional
    public void fail(SkillInvocationBatch batch, Throwable error) {
        String message = error.getMessage() == null
                ? error.getClass().getSimpleName()
                : error.getMessage();
        finish(batch, "FAILED", limit(message, 1000));
    }

    @Transactional
    public void cancel(SkillInvocationBatch batch) {
        finish(batch, "CANCELLED", "用户终止回答生成");
    }

    public List<SkillInvocationDetails> list(long skillId) {
        return jdbcTemplate.query(
                """
                SELECT invocation.id, invocation.skill_id, invocation.skill_key,
                       invocation.skill_name, invocation.agent_id, agent.name AS agent_name,
                       invocation.session_id, invocation.task_id, invocation.model_name,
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
                        resultSet.getString("status"),
                        resultSet.getObject("duration_ms", Long.class),
                        resultSet.getString("error_message"),
                        toLocalDateTime(resultSet.getTimestamp("started_at")),
                        toLocalDateTime(resultSet.getTimestamp("completed_at"))
                ),
                skillId
        );
    }

    private void finish(SkillInvocationBatch batch, String status, String errorMessage) {
        if (batch == null || batch.isEmpty()) {
            return;
        }
        long durationMs = Math.max(0, (System.nanoTime() - batch.startedAtNanos()) / 1_000_000);
        jdbcTemplate.update(
                """
                UPDATE skill_invocation
                SET status = ?, duration_ms = ?, error_message = ?, completed_at = CURRENT_TIMESTAMP(6)
                WHERE agent_id = ? AND task_id = ? AND status = 'RUNNING'
                """,
                status,
                durationMs,
                errorMessage,
                batch.agentId(),
                batch.taskId()
        );
    }

    private String limit(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private LocalDateTime toLocalDateTime(java.sql.Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
