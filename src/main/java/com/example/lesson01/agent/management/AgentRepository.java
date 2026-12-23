package com.example.lesson01.agent.management;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class AgentRepository {
    private static final String SELECT_COLUMNS = """
            id, slug, name, description, system_prompt, model_name,
            rag_context_token_budget, active, created_at, updated_at
            """;

    private final JdbcTemplate jdbcTemplate;

    public AgentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<AgentDetails> findAll() {
        List<AgentDetails> agents = jdbcTemplate.query(
                "SELECT " + SELECT_COLUMNS + " FROM agent_config ORDER BY active DESC, updated_at DESC, id DESC",
                this::mapAgent
        );
        if (agents.isEmpty()) {
            return agents;
        }

        Map<Long, List<Long>> knowledgeBaseIds = queryLongBindings(
                "SELECT agent_id, knowledge_base_id AS binding_value "
                        + "FROM agent_knowledge_base ORDER BY agent_id, knowledge_base_id"
        );
        Map<Long, List<String>> toolNames = queryStringBindings(
                "SELECT agent_id, tool_name AS binding_value FROM agent_tool ORDER BY agent_id, tool_name"
        );
        Map<Long, List<String>> mcpServerKeys = queryStringBindings(
                "SELECT agent_id, server_key AS binding_value "
                        + "FROM agent_mcp_server_binding ORDER BY agent_id, server_key"
        );
        Map<Long, List<Long>> skillIds = queryLongBindings(
                "SELECT agent_id, skill_id AS binding_value "
                        + "FROM agent_skill_binding ORDER BY agent_id, skill_id"
        );

        return agents.stream()
                .map(agent -> withBindings(
                        agent,
                        knowledgeBaseIds.getOrDefault(agent.id(), List.of()),
                        toolNames.getOrDefault(agent.id(), List.of()),
                        mcpServerKeys.getOrDefault(agent.id(), List.of()),
                        skillIds.getOrDefault(agent.id(), List.of())
                ))
                .toList();
    }

    public Optional<AgentDetails> findById(long id) {
        return jdbcTemplate.query(
                "SELECT " + SELECT_COLUMNS + " FROM agent_config WHERE id = ?",
                this::mapAgent,
                id
        ).stream().findFirst().map(this::withBindings);
    }

    public boolean slugExists(String slug, Long excludedId) {
        String sql = excludedId == null
                ? "SELECT COUNT(*) FROM agent_config WHERE slug = ?"
                : "SELECT COUNT(*) FROM agent_config WHERE slug = ? AND id <> ?";
        Integer count = excludedId == null
                ? jdbcTemplate.queryForObject(sql, Integer.class, slug)
                : jdbcTemplate.queryForObject(sql, Integer.class, slug, excludedId);
        return count != null && count > 0;
    }

    public long insert(
            String slug,
            String name,
            String description,
            String systemPrompt,
            String modelName,
            int ragContextTokenBudget,
            boolean active
    ) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            var statement = connection.prepareStatement(
                    """
                    INSERT INTO agent_config (
                        slug, name, description, system_prompt, model_name,
                        rag_context_token_budget, active
                    ) VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    new String[]{"id"}
            );
            statement.setString(1, slug);
            statement.setString(2, name);
            statement.setString(3, description);
            statement.setString(4, systemPrompt);
            statement.setString(5, modelName);
            statement.setInt(6, ragContextTokenBudget);
            statement.setBoolean(7, active);
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Agent 创建后未返回 ID");
        }
        return key.longValue();
    }

    public int update(
            long id,
            String slug,
            String name,
            String description,
            String systemPrompt,
            String modelName,
            int ragContextTokenBudget,
            boolean active
    ) {
        return jdbcTemplate.update(
                """
                UPDATE agent_config
                SET slug = ?, name = ?, description = ?, system_prompt = ?,
                    model_name = ?, rag_context_token_budget = ?, active = ?,
                    updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                """,
                slug,
                name,
                description,
                systemPrompt,
                modelName,
                ragContextTokenBudget,
                active,
                id
        );
    }

    public int updateStatus(long id, boolean active) {
        return jdbcTemplate.update(
                "UPDATE agent_config SET active = ?, updated_at = CURRENT_TIMESTAMP(6) WHERE id = ?",
                active,
                id
        );
    }

    public void replaceBindings(
            long agentId,
            List<Long> knowledgeBaseIds,
            List<String> toolNames,
            List<String> mcpServerKeys,
            List<Long> skillIds
    ) {
        jdbcTemplate.update("DELETE FROM agent_knowledge_base WHERE agent_id = ?", agentId);
        for (Long knowledgeBaseId : knowledgeBaseIds) {
            jdbcTemplate.update(
                    "INSERT INTO agent_knowledge_base (agent_id, knowledge_base_id) VALUES (?, ?)",
                    agentId,
                    knowledgeBaseId
            );
        }

        jdbcTemplate.update("DELETE FROM agent_tool WHERE agent_id = ?", agentId);
        for (String toolName : toolNames) {
            jdbcTemplate.update(
                    "INSERT INTO agent_tool (agent_id, tool_name) VALUES (?, ?)",
                    agentId,
                    toolName
            );
        }

        jdbcTemplate.update("DELETE FROM agent_mcp_server_binding WHERE agent_id = ?", agentId);
        for (String serverKey : mcpServerKeys) {
            jdbcTemplate.update(
                    "INSERT INTO agent_mcp_server_binding (agent_id, server_key) VALUES (?, ?)",
                    agentId,
                    serverKey
            );
        }

        jdbcTemplate.update("DELETE FROM agent_skill_binding WHERE agent_id = ?", agentId);
        for (Long skillId : skillIds) {
            jdbcTemplate.update(
                    "INSERT INTO agent_skill_binding (agent_id, skill_id) VALUES (?, ?)",
                    agentId,
                    skillId
            );
        }
    }

    public List<Long> activeKnowledgeBaseIds() {
        return jdbcTemplate.query(
                "SELECT id FROM knowledge_base WHERE active = TRUE ORDER BY id",
                (resultSet, rowNumber) -> resultSet.getLong("id")
        );
    }

    public int countReferences(long id) {
        Long count = jdbcTemplate.queryForObject(
                """
                SELECT
                    (SELECT COUNT(*) FROM conversation WHERE agent_id = ?) +
                    (SELECT COUNT(*) FROM agent_skill WHERE agent_id = ?) +
                    (SELECT COUNT(*) FROM mcp_server WHERE agent_id = ?) +
                    (SELECT COUNT(*) FROM evaluation_run WHERE agent_id = ?) +
                    (SELECT COUNT(*) FROM skill_invocation WHERE agent_id = ?)
                """,
                Long.class,
                id,
                id,
                id,
                id,
                id
        );
        return count == null ? 0 : Math.toIntExact(count);
    }

    public int delete(long id) {
        return jdbcTemplate.update("DELETE FROM agent_config WHERE id = ?", id);
    }

    private AgentDetails mapAgent(java.sql.ResultSet resultSet, int rowNumber) throws java.sql.SQLException {
        return new AgentDetails(
                resultSet.getLong("id"),
                resultSet.getString("slug"),
                resultSet.getString("name"),
                resultSet.getString("description"),
                resultSet.getString("system_prompt"),
                resultSet.getString("model_name"),
                resultSet.getInt("rag_context_token_budget"),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                resultSet.getBoolean("active"),
                toLocalDateTime(resultSet.getTimestamp("created_at")),
                toLocalDateTime(resultSet.getTimestamp("updated_at"))
        );
    }

    private AgentDetails withBindings(AgentDetails agent) {
        List<Long> knowledgeBaseIds = jdbcTemplate.query(
                "SELECT knowledge_base_id FROM agent_knowledge_base WHERE agent_id = ? ORDER BY knowledge_base_id",
                (resultSet, rowNumber) -> resultSet.getLong("knowledge_base_id"),
                agent.id()
        );
        List<String> toolNames = jdbcTemplate.query(
                "SELECT tool_name FROM agent_tool WHERE agent_id = ? ORDER BY tool_name",
                (resultSet, rowNumber) -> resultSet.getString("tool_name"),
                agent.id()
        );
        List<Long> skillIds = jdbcTemplate.query(
                "SELECT skill_id FROM agent_skill_binding WHERE agent_id = ? ORDER BY skill_id",
                (resultSet, rowNumber) -> resultSet.getLong("skill_id"),
                agent.id()
        );
        List<String> mcpServerKeys = jdbcTemplate.query(
                "SELECT server_key FROM agent_mcp_server_binding WHERE agent_id = ? ORDER BY server_key",
                (resultSet, rowNumber) -> resultSet.getString("server_key"),
                agent.id()
        );
        return withBindings(agent, knowledgeBaseIds, toolNames, mcpServerKeys, skillIds);
    }

    private AgentDetails withBindings(
            AgentDetails agent,
            List<Long> knowledgeBaseIds,
            List<String> toolNames,
            List<String> mcpServerKeys,
            List<Long> skillIds
    ) {
        return new AgentDetails(
                agent.id(),
                agent.slug(),
                agent.name(),
                agent.description(),
                agent.systemPrompt(),
                agent.modelName(),
                agent.ragContextTokenBudget(),
                knowledgeBaseIds,
                toolNames,
                mcpServerKeys,
                skillIds,
                agent.active(),
                agent.createdAt(),
                agent.updatedAt()
        );
    }

    private Map<Long, List<Long>> queryLongBindings(String sql) {
        Map<Long, List<Long>> bindings = new HashMap<>();
        jdbcTemplate.query(sql, (RowCallbackHandler) resultSet -> bindings
                .computeIfAbsent(resultSet.getLong("agent_id"), ignored -> new ArrayList<>())
                .add(resultSet.getLong("binding_value")));
        return bindings;
    }

    private Map<Long, List<String>> queryStringBindings(String sql) {
        Map<Long, List<String>> bindings = new HashMap<>();
        jdbcTemplate.query(sql, (RowCallbackHandler) resultSet -> bindings
                .computeIfAbsent(resultSet.getLong("agent_id"), ignored -> new ArrayList<>())
                .add(resultSet.getString("binding_value")));
        return bindings;
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
