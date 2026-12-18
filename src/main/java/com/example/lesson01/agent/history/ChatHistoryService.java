package com.example.lesson01.agent.history;

import com.example.lesson01.agent.TokenUsageDetails;
import com.example.lesson01.agent.tool.ToolExecutionDetails;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ChatHistoryService {
    private static final String AGENT_SLUG = "java-learning-assistant";
    private static final int TITLE_LENGTH = 80;
    private static final int PROMPT_MESSAGE_LIMIT = 10;

    private final JdbcTemplate jdbcTemplate;

    public ChatHistoryService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public synchronized void startTurn(String sessionId, String taskId, String userMessage) {
        if (taskExists(taskId)) {
            throw new IllegalArgumentException("taskId 已存在: " + taskId);
        }

        Long conversationId = findConversationId(sessionId);
        if (conversationId == null) {
            Long agentId = jdbcTemplate.queryForObject(
                    "SELECT id FROM agent_config WHERE slug = ?",
                    Long.class,
                    AGENT_SLUG
            );
            if (agentId == null) {
                throw new IllegalStateException("学习助手配置缺少有效 ID: " + AGENT_SLUG);
            }
            jdbcTemplate.update(
                    "INSERT INTO conversation (agent_id, session_id, title) VALUES (?, ?, ?)",
                    agentId,
                    sessionId,
                    createTitle(userMessage)
            );
            conversationId = findConversationId(sessionId);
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

    @Transactional
    public void saveAssistantMessage(String sessionId, String taskId, String content) {
        saveAssistantMessage(sessionId, taskId, content, null);
    }

    @Transactional
    public void saveAssistantMessage(
            String sessionId,
            String taskId,
            String content,
            TokenUsageDetails usage
    ) {
        Long conversationId = findConversationId(sessionId);
        if (conversationId == null) {
            throw new IllegalStateException("会话不存在: " + sessionId);
        }

        jdbcTemplate.update(
                """
                INSERT INTO chat_message (
                    conversation_id, task_id, role, content,
                    prompt_tokens, completion_tokens, total_tokens
                ) VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                conversationId,
                taskId,
                "ASSISTANT",
                content,
                usage == null ? null : usage.promptTokens(),
                usage == null ? null : usage.completionTokens(),
                usage == null ? null : usage.totalTokens()
        );
        touchConversation(conversationId);
    }

    public List<ConversationSummary> listConversations() {
        return jdbcTemplate.query(
                """
                SELECT c.id, c.session_id, c.title, c.created_at, c.updated_at,
                       COUNT(m.id) AS message_count
                FROM conversation c
                LEFT JOIN chat_message m ON m.conversation_id = c.id
                GROUP BY c.id, c.session_id, c.title, c.created_at, c.updated_at
                ORDER BY c.updated_at DESC, c.id DESC
                """,
                (resultSet, rowNumber) -> {
                    long conversationId = resultSet.getLong("id");
                    return new ConversationSummary(
                            resultSet.getString("session_id"),
                            resultSet.getString("title"),
                            findLastMessage(conversationId),
                            resultSet.getInt("message_count"),
                            toLocalDateTime(resultSet.getTimestamp("created_at")),
                            toLocalDateTime(resultSet.getTimestamp("updated_at"))
                    );
                }
        );
    }

    public List<StoredChatMessage> getMessages(String sessionId) {
        Map<String, List<StoredToolExecution>> toolsByTaskId = getToolExecutions(sessionId).stream()
                .collect(Collectors.groupingBy(StoredToolExecution::taskId));

        return jdbcTemplate.query(
                """
                SELECT m.id, c.session_id, m.task_id, m.role, m.content, m.created_at,
                       m.prompt_tokens, m.completion_tokens, m.total_tokens
                FROM chat_message m
                JOIN conversation c ON c.id = m.conversation_id
                WHERE c.session_id = ?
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
                                : List.of()
                ),
                sessionId
        );
    }

    @Transactional
    public boolean deleteConversation(String sessionId) {
        Long conversationId = findConversationId(sessionId);
        if (conversationId == null) {
            return false;
        }

        jdbcTemplate.update(
                "DELETE FROM tool_execution WHERE conversation_id = ?",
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

    private List<StoredToolExecution> getToolExecutions(String sessionId) {
        return jdbcTemplate.query(
                """
                SELECT te.id, te.tool_name, te.source_type, te.status,
                       te.request_json, te.response_json, te.duration_ms,
                       te.created_at, m.task_id
                FROM tool_execution te
                JOIN chat_message m ON m.id = te.message_id
                JOIN conversation c ON c.id = te.conversation_id
                WHERE c.session_id = ?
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
                sessionId
        );
    }

    public List<ChatPromptMessage> getPromptMessages(String sessionId) {
        List<ChatPromptMessage> recentMessages = jdbcTemplate.query(
                """
                SELECT m.role, m.content
                FROM chat_message m
                JOIN conversation c ON c.id = m.conversation_id
                WHERE c.session_id = ?
                ORDER BY m.created_at DESC, m.id DESC
                LIMIT ?
                """,
                (resultSet, rowNumber) -> new ChatPromptMessage(
                        resultSet.getString("role"),
                        resultSet.getString("content")
                ),
                sessionId,
                PROMPT_MESSAGE_LIMIT
        ).reversed();

        return recentMessages.stream()
                .dropWhile(message -> "ASSISTANT".equals(message.role()))
                .toList();
    }

    private Long findConversationId(String sessionId) {
        List<Long> ids = jdbcTemplate.query(
                "SELECT id FROM conversation WHERE session_id = ?",
                (resultSet, rowNumber) -> resultSet.getLong("id"),
                sessionId
        );
        return ids.isEmpty() ? null : ids.getFirst();
    }

    private boolean taskExists(String taskId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM chat_message WHERE task_id = ?",
                Integer.class,
                taskId
        );
        return count != null && count > 0;
    }

    private String findLastMessage(long conversationId) {
        List<String> messages = jdbcTemplate.query(
                """
                SELECT content FROM chat_message
                WHERE conversation_id = ?
                ORDER BY created_at DESC, id DESC
                LIMIT 1
                """,
                (resultSet, rowNumber) -> resultSet.getString("content"),
                conversationId
        );
        return messages.isEmpty() ? "" : messages.getFirst();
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
}
