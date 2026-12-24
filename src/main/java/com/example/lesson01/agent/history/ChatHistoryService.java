package com.example.lesson01.agent.history;

import com.example.lesson01.agent.TokenUsageDetails;
import com.example.lesson01.agent.ReasoningTraceDetails;
import com.example.lesson01.agent.ThinkingStepDetails;
import com.example.lesson01.agent.tool.ToolExecutionDetails;
import com.example.lesson01.knowledge.KnowledgeSearchResult;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ChatHistoryService {
    private static final int TITLE_LENGTH = 80;
    private static final int PROMPT_MESSAGE_LIMIT = 10;
    private static final int SESSION_LOCK_COUNT = 64;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final Object[] sessionLocks = new Object[SESSION_LOCK_COUNT];

    public ChatHistoryService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        java.util.Arrays.setAll(sessionLocks, ignored -> new Object());
    }

    @Transactional
    public void startTurn(long userId, long agentId, String sessionId, String taskId, String userMessage) {
        synchronized (sessionLock(sessionId)) {
            startTurnLocked(userId, agentId, sessionId, taskId, userMessage, "CHAT");
        }
    }

    @Transactional
    public void startEvaluationTurn(long agentId, String sessionId, String taskId, String userMessage) {
        synchronized (sessionLock(sessionId)) {
            startTurnLocked(null, agentId, sessionId, taskId, userMessage, "EVALUATION");
        }
    }

    private void startTurnLocked(
            Long userId,
            long agentId,
            String sessionId,
            String taskId,
            String userMessage,
            String sourceType
    ) {
        if (taskExists(taskId)) {
            throw new IllegalArgumentException("taskId 已存在: " + taskId);
        }

        Long conversationId = findConversationId(userId, agentId, sessionId);
        if (conversationId == null) {
            if (sessionExists(sessionId)) {
                throw new IllegalArgumentException("会话不属于当前用户或 Agent: " + sessionId);
            }
            jdbcTemplate.update(
                    """
                    INSERT INTO conversation (user_id, agent_id, session_id, title, source_type)
                    VALUES (?, ?, ?, ?, ?)
                    """,
                    userId,
                    agentId,
                    sessionId,
                    createTitle(userMessage),
                    sourceType
            );
            conversationId = findConversationId(userId, agentId, sessionId);
            if (conversationId == null) {
                throw new IllegalStateException("会话创建后无法读取: " + sessionId);
            }
        }

        jdbcTemplate.update(
                "INSERT INTO chat_message (conversation_id, task_id, role, content) VALUES (?, ?, ?, ?)",
                conversationId,
                taskId,
                "USER",
                userMessage
        );
        touchConversation(conversationId);
    }

    private Object sessionLock(String sessionId) {
        return sessionLocks[Math.floorMod(sessionId.hashCode(), SESSION_LOCK_COUNT)];
    }

    @Transactional
    public void saveAssistantMessage(
            long userId,
            long agentId,
            String sessionId,
            String taskId,
            String content
    ) {
        saveAssistantMessage(userId, agentId, sessionId, taskId, content, null);
    }

    @Transactional
    public long saveAssistantMessage(
            long userId,
            long agentId,
            String sessionId,
            String taskId,
            String content,
            TokenUsageDetails usage
    ) {
        return saveAssistantMessage(userId, agentId, sessionId, taskId, content, usage, null);
    }

    @Transactional
    public long saveAssistantMessage(
            long userId,
            long agentId,
            String sessionId,
            String taskId,
            String content,
            TokenUsageDetails usage,
            ReasoningTraceDetails reasoning
    ) {
        return saveAssistantMessageForOwner(userId, agentId, sessionId, taskId, content, usage, reasoning);
    }

    @Transactional
    public long saveEvaluationAssistantMessage(
            long agentId,
            String sessionId,
            String taskId,
            String content,
            TokenUsageDetails usage
    ) {
        return saveEvaluationAssistantMessage(agentId, sessionId, taskId, content, usage, null);
    }

    @Transactional
    public long saveEvaluationAssistantMessage(
            long agentId,
            String sessionId,
            String taskId,
            String content,
            TokenUsageDetails usage,
            ReasoningTraceDetails reasoning
    ) {
        return saveAssistantMessageForOwner(null, agentId, sessionId, taskId, content, usage, reasoning);
    }

    private long saveAssistantMessageForOwner(
            Long userId,
            long agentId,
            String sessionId,
            String taskId,
            String content,
            TokenUsageDetails usage,
            ReasoningTraceDetails reasoning
    ) {
        Long conversationId = findConversationId(userId, agentId, sessionId);
        if (conversationId == null) {
            throw new IllegalStateException("会话不存在: " + sessionId);
        }

        KeyHolder keyHolder = new GeneratedKeyHolder();
        Long finalConversationId = conversationId;
        jdbcTemplate.update(connection -> {
            var statement = connection.prepareStatement(
                    """
                    INSERT INTO chat_message (
                        conversation_id, task_id, role, content,
                        prompt_tokens, completion_tokens, total_tokens,
                        reasoning_summary, reasoning_content, reasoning_steps_json,
                        reasoning_model, reasoning_duration_ms,
                        reasoning_citation_count, reasoning_tool_count
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    new String[]{"id"}
            );
            statement.setLong(1, finalConversationId);
            statement.setString(2, taskId);
            statement.setString(3, "ASSISTANT");
            statement.setString(4, content);
            setNullableInteger(statement, 5, usage == null ? null : usage.promptTokens());
            setNullableInteger(statement, 6, usage == null ? null : usage.completionTokens());
            setNullableInteger(statement, 7, usage == null ? null : usage.totalTokens());
            statement.setString(8, reasoning == null ? null : reasoning.summary());
            statement.setString(9, reasoning == null ? null : reasoning.content());
            statement.setString(10, reasoning == null ? null : writeThinkingSteps(reasoning.steps()));
            statement.setString(11, reasoning == null ? null : reasoning.model());
            setNullableLong(statement, 12, reasoning == null ? null : reasoning.durationMs());
            setNullableInteger(statement, 13, reasoning == null ? null : reasoning.citationCount());
            setNullableInteger(statement, 14, reasoning == null ? null : reasoning.toolCount());
            return statement;
        }, keyHolder);
        touchConversation(conversationId);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("助手消息保存后未返回 ID");
        }
        return key.longValue();
    }

    public List<ConversationSummary> listConversations(long userId, long agentId) {
        return listConversations(userId, agentId, 1, 20).items();
    }

    public ConversationPage listConversations(long userId, long agentId, int page, int pageSize) {
        int normalizedPage = Math.max(page, 1);
        int normalizedPageSize = Math.min(Math.max(pageSize, 1), 100);
        long offset = (long) (normalizedPage - 1) * normalizedPageSize;
        List<ConversationSummary> conversations = jdbcTemplate.query(
                """
                SELECT c.id, c.session_id, c.title, c.created_at, c.updated_at,
                       COUNT(m.id) AS message_count
                FROM conversation c
                LEFT JOIN chat_message m ON m.conversation_id = c.id
                WHERE c.user_id = ? AND c.agent_id = ? AND c.source_type = 'CHAT'
                GROUP BY c.id, c.session_id, c.title, c.created_at, c.updated_at
                ORDER BY c.updated_at DESC, c.id DESC
                LIMIT ? OFFSET ?
                """,
                (resultSet, rowNumber) -> new ConversationSummary(
                        resultSet.getString("session_id"),
                        resultSet.getString("title"),
                        resultSet.getInt("message_count"),
                        toLocalDateTime(resultSet.getTimestamp("created_at")),
                        toLocalDateTime(resultSet.getTimestamp("updated_at"))
                ),
                userId,
                agentId,
                normalizedPageSize + 1,
                offset
        );
        boolean hasMore = conversations.size() > normalizedPageSize;
        List<ConversationSummary> items = hasMore
                ? conversations.subList(0, normalizedPageSize)
                : conversations;
        return new ConversationPage(List.copyOf(items), normalizedPage, normalizedPageSize, hasMore);
    }

    public List<StoredChatMessage> getMessages(long userId, long agentId, String sessionId) {
        Map<String, List<StoredToolExecution>> toolsByTaskId = getToolExecutions(userId, agentId, sessionId).stream()
                .collect(Collectors.groupingBy(StoredToolExecution::taskId));
        Map<Long, List<KnowledgeSearchResult>> citationsByMessageId = getCitations(userId, agentId, sessionId).stream()
                .collect(Collectors.groupingBy(
                        StoredCitation::messageId,
                        Collectors.mapping(StoredCitation::citation, Collectors.toList())
                ));

        return jdbcTemplate.query(
                """
                SELECT m.id, c.session_id, m.task_id, m.role, m.content, m.created_at,
                       m.prompt_tokens, m.completion_tokens, m.total_tokens,
                       m.reasoning_summary, m.reasoning_content, m.reasoning_steps_json,
                       m.reasoning_model, m.reasoning_duration_ms,
                       m.reasoning_citation_count, m.reasoning_tool_count
                FROM chat_message m
                JOIN conversation c ON c.id = m.conversation_id
                WHERE c.user_id = ? AND c.agent_id = ? AND c.session_id = ?
                ORDER BY m.created_at, m.id
                """,
                (resultSet, rowNumber) -> new StoredChatMessage(
                        resultSet.getLong("id"),
                        resultSet.getString("session_id"),
                        resultSet.getString("task_id"),
                        resultSet.getString("role"),
                        resultSet.getString("content"),
                        toLocalDateTime(resultSet.getTimestamp("created_at")),
                        toTokenUsage(
                                resultSet.getObject("prompt_tokens", Integer.class),
                                resultSet.getObject("completion_tokens", Integer.class),
                                resultSet.getObject("total_tokens", Integer.class)
                        ),
                        "ASSISTANT".equals(resultSet.getString("role"))
                                ? toolsByTaskId.getOrDefault(
                                        resultSet.getString("task_id"),
                                        List.of()
                                ).stream().map(StoredToolExecution::details).toList()
                                : List.of(),
                        "ASSISTANT".equals(resultSet.getString("role"))
                                ? citationsByMessageId.getOrDefault(resultSet.getLong("id"), List.of())
                                : List.of(),
                        "ASSISTANT".equals(resultSet.getString("role"))
                                ? toReasoning(
                                        resultSet.getString("reasoning_summary"),
                                        resultSet.getString("reasoning_content"),
                                        resultSet.getString("reasoning_steps_json"),
                                        resultSet.getString("reasoning_model"),
                                        resultSet.getObject("reasoning_duration_ms", Long.class),
                                        resultSet.getObject("reasoning_citation_count", Integer.class),
                                        resultSet.getObject("reasoning_tool_count", Integer.class)
                                )
                                : null
                ),
                userId,
                agentId,
                sessionId
        );
    }

    @Transactional
    public boolean deleteConversation(long userId, long agentId, String sessionId) {
        Long conversationId = findConversationId(userId, agentId, sessionId);
        if (conversationId == null) {
            return false;
        }

        jdbcTemplate.update(
                """
                DELETE FROM evaluation_event
                WHERE run_id IN (
                    SELECT id FROM evaluation_run WHERE agent_id = ? AND session_id = ?
                )
                """,
                agentId,
                sessionId
        );
        jdbcTemplate.update(
                "DELETE FROM evaluation_run WHERE agent_id = ? AND session_id = ?",
                agentId,
                sessionId
        );
        jdbcTemplate.update(
                "DELETE FROM tool_execution WHERE conversation_id = ?",
                conversationId
        );
        jdbcTemplate.update(
                "DELETE FROM message_citation WHERE message_id IN (SELECT id FROM chat_message WHERE conversation_id = ?)",
                conversationId
        );
        jdbcTemplate.update(
                "DELETE FROM chat_message WHERE conversation_id = ?",
                conversationId
        );
        return jdbcTemplate.update(
                "DELETE FROM conversation WHERE id = ?",
                conversationId
        ) == 1;
    }

    private List<StoredToolExecution> getToolExecutions(long userId, long agentId, String sessionId) {
        return jdbcTemplate.query(
                """
                SELECT te.id, te.tool_name, te.source_type, te.status,
                       te.request_json, te.response_json, te.duration_ms,
                       te.created_at, m.task_id
                FROM tool_execution te
                JOIN chat_message m ON m.id = te.message_id
                JOIN conversation c ON c.id = te.conversation_id
                WHERE c.user_id = ? AND c.agent_id = ? AND c.session_id = ?
                ORDER BY te.created_at, te.id
                """,
                (resultSet, rowNumber) -> new StoredToolExecution(
                        new ToolExecutionDetails(
                                Long.toString(resultSet.getLong("id")),
                                resultSet.getString("tool_name"),
                                resultSet.getString("source_type"),
                                resultSet.getString("status"),
                                resultSet.getString("request_json"),
                                resultSet.getString("response_json"),
                                resultSet.getObject("duration_ms", Long.class),
                                toLocalDateTime(resultSet.getTimestamp("created_at"))
                        ),
                        resultSet.getString("task_id")
                ),
                userId,
                agentId,
                sessionId
        );
    }

    private List<StoredCitation> getCitations(long userId, long agentId, String sessionId) {
        return jdbcTemplate.query(
                """
                SELECT mc.message_id, mc.chunk_id, mc.document_id, mc.score, mc.excerpt,
                       kd.file_name, kc.page_number, kc.section_title, kc.token_count
                FROM message_citation mc
                JOIN chat_message m ON m.id = mc.message_id
                JOIN conversation c ON c.id = m.conversation_id
                JOIN knowledge_document kd ON kd.id = mc.document_id
                JOIN knowledge_chunk kc ON kc.id = mc.chunk_id
                WHERE c.user_id = ? AND c.agent_id = ? AND c.session_id = ?
                ORDER BY mc.message_id, mc.citation_order
                """,
                (resultSet, rowNumber) -> new StoredCitation(
                        resultSet.getLong("message_id"),
                        new KnowledgeSearchResult(
                                resultSet.getLong("chunk_id"),
                                resultSet.getLong("document_id"),
                                resultSet.getString("file_name"),
                                resultSet.getObject("page_number", Integer.class),
                                resultSet.getString("section_title"),
                                resultSet.getString("excerpt"),
                                resultSet.getObject("token_count", Integer.class),
                                resultSet.getDouble("score")
                        )
                ),
                userId,
                agentId,
                sessionId
        );
    }

    public List<ChatPromptMessage> getPromptMessages(long userId, long agentId, String sessionId) {
        return getPromptMessagesForOwner(userId, agentId, sessionId);
    }

    public List<ChatPromptMessage> getEvaluationPromptMessages(long agentId, String sessionId) {
        return getPromptMessagesForOwner(null, agentId, sessionId);
    }

    private List<ChatPromptMessage> getPromptMessagesForOwner(Long userId, long agentId, String sessionId) {
        List<ChatPromptMessage> recentMessages = jdbcTemplate.query(
                """
                SELECT m.role, m.content
                FROM chat_message m
                JOIN conversation c ON c.id = m.conversation_id
                WHERE ((? IS NULL AND c.user_id IS NULL) OR c.user_id = ?)
                  AND c.agent_id = ? AND c.session_id = ?
                ORDER BY m.created_at DESC, m.id DESC
                LIMIT ?
                """,
                (resultSet, rowNumber) -> new ChatPromptMessage(
                        resultSet.getString("role"),
                        resultSet.getString("content")
                ),
                userId,
                userId,
                agentId,
                sessionId,
                PROMPT_MESSAGE_LIMIT
        ).reversed();

        return recentMessages.stream()
                .dropWhile(message -> "ASSISTANT".equals(message.role()))
                .toList();
    }

    public boolean ownsConversation(long userId, long agentId, String sessionId) {
        return findConversationId(userId, agentId, sessionId) != null;
    }

    private Long findConversationId(Long userId, long agentId, String sessionId) {
        List<Long> ids = jdbcTemplate.query(
                """
                SELECT id FROM conversation
                WHERE ((? IS NULL AND user_id IS NULL) OR user_id = ?)
                  AND agent_id = ? AND session_id = ?
                """,
                (resultSet, rowNumber) -> resultSet.getLong("id"),
                userId,
                userId,
                agentId,
                sessionId
        );
        return ids.isEmpty() ? null : ids.getFirst();
    }

    private boolean sessionExists(String sessionId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM conversation WHERE session_id = ?",
                Integer.class,
                sessionId
        );
        return count != null && count > 0;
    }

    private boolean taskExists(String taskId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM chat_message WHERE task_id = ?",
                Integer.class,
                taskId
        );
        return count != null && count > 0;
    }

    private void touchConversation(long conversationId) {
        jdbcTemplate.update(
                "UPDATE conversation SET updated_at = CURRENT_TIMESTAMP(6) WHERE id = ?",
                conversationId
        );
    }

    private String createTitle(String message) {
        String normalized = message.strip().replaceAll("\\s+", " ");
        return normalized.length() <= TITLE_LENGTH
                ? normalized
                : normalized.substring(0, TITLE_LENGTH);
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private TokenUsageDetails toTokenUsage(
            Integer promptTokens,
            Integer completionTokens,
            Integer totalTokens
    ) {
        if (promptTokens == null && completionTokens == null && totalTokens == null) {
            return null;
        }
        return new TokenUsageDetails(
                promptTokens == null ? 0 : promptTokens,
                completionTokens == null ? 0 : completionTokens,
                totalTokens == null ? 0 : totalTokens
        );
    }

    private void setNullableInteger(java.sql.PreparedStatement statement, int index, Integer value)
            throws java.sql.SQLException {
        if (value == null) {
            statement.setNull(index, Types.INTEGER);
        }
        else {
            statement.setInt(index, value);
        }
    }

    private void setNullableLong(java.sql.PreparedStatement statement, int index, Long value)
            throws java.sql.SQLException {
        if (value == null) {
            statement.setNull(index, Types.BIGINT);
        }
        else {
            statement.setLong(index, value);
        }
    }

    private ReasoningTraceDetails toReasoning(
            String summary,
            String content,
            String thinkingStepsJson,
            String model,
            Long durationMs,
            Integer citationCount,
            Integer toolCount
    ) {
        if (summary == null || summary.isBlank()) {
            return null;
        }
        return new ReasoningTraceDetails(
                summary,
                content,
                model == null ? "未知模型" : model,
                durationMs == null ? 0 : durationMs,
                citationCount == null ? 0 : citationCount,
                toolCount == null ? 0 : toolCount,
                readThinkingSteps(thinkingStepsJson)
        );
    }

    private String writeThinkingSteps(List<ThinkingStepDetails> steps) {
        try {
            return objectMapper.writeValueAsString(steps == null ? List.of() : steps);
        }
        catch (Exception error) {
            throw new IllegalStateException("无法保存思考过程", error);
        }
    }

    private List<ThinkingStepDetails> readThinkingSteps(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(value, new TypeReference<>() {
            });
        }
        catch (Exception error) {
            throw new IllegalStateException("无法读取思考过程", error);
        }
    }

    private record StoredCitation(long messageId, KnowledgeSearchResult citation) {
    }
}
