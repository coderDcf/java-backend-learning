package com.example.lesson01.evaluation;

import com.example.lesson01.agent.TokenUsageDetails;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.example.lesson01.evaluation.EvaluationModels.RunDetails;
import static com.example.lesson01.evaluation.EvaluationModels.RunPage;
import static com.example.lesson01.evaluation.EvaluationModels.RunSummary;
import static com.example.lesson01.evaluation.EvaluationModels.TraceEvent;

@Service
public class EvaluationTraceService {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public EvaluationTraceService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public EvaluationTraceContext start(
            long agentId,
            String sessionId,
            String taskId,
            String provider,
            String model,
            String userMessage
    ) {
        EvaluationTraceContext trace = new EvaluationTraceContext(
                agentId,
                sessionId,
                taskId,
                provider,
                model,
                userMessage
        );
        record(trace, "TURN_STARTED", "input", "收到用户问题", Map.of(
                "agentId", agentId,
                "sessionId", sessionId,
                "taskId", taskId,
                "provider", provider,
                "model", model,
                "message", userMessage
        ));
        return trace;
    }

    public void record(
            EvaluationTraceContext trace,
            String eventType,
            String stage,
            String title,
            Object payload
    ) {
        record(trace, eventType, stage, title, payload, null);
    }

    public void record(
            EvaluationTraceContext trace,
            String eventType,
            String stage,
            String title,
            Object payload,
            Long durationMs
    ) {
        if (trace == null) {
            return;
        }
        trace.addEvent(eventType, stage, title, toJson(payload), durationMs);
    }

    @Transactional
    public void complete(
            EvaluationTraceContext trace,
            String responseText,
            TokenUsageDetails usage
    ) {
        record(trace, "TURN_COMPLETED", "output", "回答生成完成", Map.of(
                "response", responseText,
                "usage", usage == null ? Map.of() : usage
        ), trace.elapsedMillis());
        persist(trace, "COMPLETED", responseText, null, usage);
    }

    @Transactional
    public void cancel(
            EvaluationTraceContext trace,
            String responseText,
            TokenUsageDetails usage
    ) {
        record(trace, "TURN_CANCELLED", "output", "用户终止回答生成", Map.of(
                "response", responseText,
                "usage", usage == null ? Map.of() : usage
        ), trace.elapsedMillis());
        persist(trace, "CANCELLED", responseText, "用户终止回答生成", usage);
    }

    @Transactional
    public void fail(EvaluationTraceContext trace, Throwable error) {
        String message = error.getMessage() == null
                ? error.getClass().getSimpleName()
                : error.getMessage();
        record(trace, "ERROR", "error", "运行失败", Map.of(
                "errorType", error.getClass().getName(),
                "message", message
        ), trace.elapsedMillis());
        persist(trace, "FAILED", null, message, null);
    }

    public List<RunSummary> listRuns(long agentId, String query, String status) {
        return listRuns(agentId, query, status, 100);
    }

    public List<RunSummary> listRuns(long agentId, String query, String status, int limit) {
        return listRuns(agentId, query, status, 1, limit).items();
    }

    public RunPage listRuns(
            long agentId,
            String query,
            String status,
            int page,
            int pageSize
    ) {
        String normalizedQuery = query == null ? "" : query.strip().toLowerCase();
        String normalizedStatus = status == null ? "" : status.strip().toUpperCase();
        int normalizedPage = Math.max(page, 1);
        int normalizedPageSize = Math.min(Math.max(pageSize, 1), 100);
        long offset = (long) (normalizedPage - 1) * normalizedPageSize;
        List<RunSummary> runs = jdbcTemplate.query(
                """
                SELECT id, agent_id, session_id, task_id, status, provider, model_name,
                       user_message, response_text, prompt_tokens, completion_tokens,
                       total_tokens, duration_ms, event_count, started_at, completed_at
                FROM evaluation_run
                WHERE agent_id = ?
                  AND (? = '' OR LOWER(session_id) LIKE ? OR LOWER(task_id) LIKE ?
                       OR LOWER(user_message) LIKE ? OR LOWER(model_name) LIKE ?)
                  AND (? = '' OR status = ?)
                ORDER BY started_at DESC, id DESC
                LIMIT ? OFFSET ?
                """,
                (resultSet, rowNumber) -> new RunSummary(
                        resultSet.getLong("id"),
                        resultSet.getLong("agent_id"),
                        resultSet.getString("session_id"),
                        resultSet.getString("task_id"),
                        resultSet.getString("status"),
                        resultSet.getString("provider"),
                        resultSet.getString("model_name"),
                        resultSet.getString("user_message"),
                        preview(resultSet.getString("response_text")),
                        resultSet.getObject("prompt_tokens", Integer.class),
                        resultSet.getObject("completion_tokens", Integer.class),
                        resultSet.getObject("total_tokens", Integer.class),
                        resultSet.getLong("duration_ms"),
                        resultSet.getInt("event_count"),
                        toLocalDateTime(resultSet.getTimestamp("started_at")),
                        toLocalDateTime(resultSet.getTimestamp("completed_at"))
                ),
                agentId,
                normalizedQuery,
                like(normalizedQuery),
                like(normalizedQuery),
                like(normalizedQuery),
                like(normalizedQuery),
                normalizedStatus,
                normalizedStatus,
                normalizedPageSize + 1,
                offset
        );
        boolean hasMore = runs.size() > normalizedPageSize;
        List<RunSummary> items = hasMore ? runs.subList(0, normalizedPageSize) : runs;
        return new RunPage(List.copyOf(items), normalizedPage, normalizedPageSize, hasMore);
    }

    public RunDetails getRun(long agentId, long runId) {
        List<RunDetails> runs = jdbcTemplate.query(
                """
                SELECT id, agent_id, session_id, task_id, status, provider, model_name,
                       user_message, response_text, error_message,
                       prompt_tokens, completion_tokens, total_tokens,
                       duration_ms, event_count, started_at, completed_at
                FROM evaluation_run
                WHERE agent_id = ? AND id = ?
                """,
                (resultSet, rowNumber) -> new RunDetails(
                        resultSet.getLong("id"),
                        resultSet.getLong("agent_id"),
                        resultSet.getString("session_id"),
                        resultSet.getString("task_id"),
                        resultSet.getString("status"),
                        resultSet.getString("provider"),
                        resultSet.getString("model_name"),
                        resultSet.getString("user_message"),
                        resultSet.getString("response_text"),
                        resultSet.getString("error_message"),
                        resultSet.getObject("prompt_tokens", Integer.class),
                        resultSet.getObject("completion_tokens", Integer.class),
                        resultSet.getObject("total_tokens", Integer.class),
                        resultSet.getLong("duration_ms"),
                        resultSet.getInt("event_count"),
                        toLocalDateTime(resultSet.getTimestamp("started_at")),
                        toLocalDateTime(resultSet.getTimestamp("completed_at")),
                        listEvents(runId)
                ),
                agentId,
                runId
        );
        if (runs.isEmpty()) {
            throw new IllegalArgumentException("运行追踪不存在: " + runId);
        }
        return runs.getFirst();
    }

    public Long findRunId(String taskId) {
        return jdbcTemplate.query(
                "SELECT id FROM evaluation_run WHERE task_id = ?",
                (resultSet, rowNumber) -> resultSet.getLong("id"),
                taskId
        ).stream().findFirst().orElse(null);
    }

    private void persist(
            EvaluationTraceContext trace,
            String status,
            String responseText,
            String errorMessage,
            TokenUsageDetails usage
    ) {
        if (!trace.markFinished()) {
            return;
        }
        List<EvaluationTraceContext.EventDraft> events = trace.events();
        LocalDateTime completedAt = LocalDateTime.now();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    """
                    INSERT INTO evaluation_run (
                        agent_id, session_id, task_id, status, provider, model_name,
                        user_message, response_text, error_message,
                        prompt_tokens, completion_tokens, total_tokens,
                        duration_ms, event_count, started_at, completed_at
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    new String[]{"id"}
            );
            statement.setLong(1, trace.agentId());
            statement.setString(2, trace.sessionId());
            statement.setString(3, trace.taskId());
            statement.setString(4, status);
            statement.setString(5, trace.provider());
            statement.setString(6, trace.model());
            statement.setString(7, trace.userMessage());
            statement.setString(8, responseText);
            statement.setString(9, errorMessage);
            setNullableInteger(statement, 10, usage == null ? null : usage.promptTokens());
            setNullableInteger(statement, 11, usage == null ? null : usage.completionTokens());
            setNullableInteger(statement, 12, usage == null ? null : usage.totalTokens());
            statement.setLong(13, trace.elapsedMillis());
            statement.setInt(14, events.size());
            statement.setTimestamp(15, Timestamp.valueOf(trace.startedAt()));
            statement.setTimestamp(16, Timestamp.valueOf(completedAt));
            return statement;
        }, keyHolder);

        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("运行追踪保存后未返回 ID");
        }
        saveEvents(key.longValue(), events);
    }

    private void saveEvents(long runId, List<EvaluationTraceContext.EventDraft> events) {
        jdbcTemplate.batchUpdate(
                """
                INSERT INTO evaluation_event (
                    run_id, sequence_no, event_type, stage, title,
                    payload_json, duration_ms, offset_ms, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement statement, int index) throws SQLException {
                        EvaluationTraceContext.EventDraft event = events.get(index);
                        statement.setLong(1, runId);
                        statement.setInt(2, event.sequence());
                        statement.setString(3, event.eventType());
                        statement.setString(4, event.stage());
                        statement.setString(5, event.title());
                        statement.setString(6, event.payloadJson());
                        setNullableLong(statement, 7, event.durationMs());
                        statement.setLong(8, event.offsetMs());
                        statement.setTimestamp(9, Timestamp.valueOf(event.createdAt()));
                    }

                    @Override
                    public int getBatchSize() {
                        return events.size();
                    }
                }
        );
    }

    private List<TraceEvent> listEvents(long runId) {
        return jdbcTemplate.query(
                """
                SELECT id, sequence_no, event_type, stage, title,
                       CASE
                           WHEN event_type = 'MODEL_RESPONSE_CHUNK'
                               THEN '{"compacted":true,"message":"历史流式分块已压缩"}'
                           ELSE payload_json
                       END AS payload_json,
                       duration_ms, offset_ms, created_at
                FROM evaluation_event
                WHERE run_id = ?
                ORDER BY sequence_no
                """,
                (resultSet, rowNumber) -> new TraceEvent(
                        resultSet.getLong("id"),
                        resultSet.getInt("sequence_no"),
                        resultSet.getString("event_type"),
                        resultSet.getString("stage"),
                        resultSet.getString("title"),
                        resultSet.getString("payload_json"),
                        resultSet.getObject("duration_ms", Long.class),
                        resultSet.getLong("offset_ms"),
                        toLocalDateTime(resultSet.getTimestamp("created_at"))
                ),
                runId
        );
    }

    private String toJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload == null ? Map.of() : payload);
        }
        catch (JsonProcessingException error) {
            Map<String, Object> fallback = new LinkedHashMap<>();
            fallback.put("serializationError", error.getOriginalMessage());
            fallback.put("rawValue", String.valueOf(payload));
            try {
                return objectMapper.writeValueAsString(fallback);
            }
            catch (JsonProcessingException ignored) {
                return "{\"serializationError\":\"无法序列化追踪数据\"}";
            }
        }
    }

    private String preview(String value) {
        if (value == null) {
            return "";
        }
        String normalized = value.strip().replaceAll("\\s+", " ");
        return normalized.length() <= 160 ? normalized : normalized.substring(0, 160);
    }

    private String like(String query) {
        return "%" + query + "%";
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private void setNullableInteger(PreparedStatement statement, int index, Integer value)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.INTEGER);
        }
        else {
            statement.setInt(index, value);
        }
    }

    private void setNullableLong(PreparedStatement statement, int index, Long value)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.BIGINT);
        }
        else {
            statement.setLong(index, value);
        }
    }
}
