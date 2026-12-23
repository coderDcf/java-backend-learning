package com.example.lesson01.agent.skill;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Repository
public class SkillRepository {
    private final JdbcTemplate jdbcTemplate;

    public SkillRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<SkillDetails> findAll() {
        List<SkillRow> rows = jdbcTemplate.query(
                """
                SELECT skill.id, skill.skill_key, skill.name, skill.description,
                       skill.instructions, skill.priority, skill.active,
                       (SELECT COUNT(*) FROM agent_skill_binding binding
                        WHERE binding.skill_id = skill.id) AS agent_count,
                       (SELECT COUNT(*) FROM skill_invocation invocation
                        WHERE invocation.skill_id = skill.id) AS invocation_count,
                       (SELECT MAX(invocation.started_at) FROM skill_invocation invocation
                        WHERE invocation.skill_id = skill.id) AS last_invoked_at,
                       skill.created_at, skill.updated_at
                FROM skill_config skill
                ORDER BY skill.active DESC, skill.priority, skill.updated_at DESC, skill.id DESC
                """,
                this::mapSkillRow
        );
        SkillRelations relations = loadRelations();
        return rows.stream().map(row -> toDetails(row, relations)).toList();
    }

    public Optional<SkillDetails> findById(long id) {
        return jdbcTemplate.query(
                """
                SELECT skill.id, skill.skill_key, skill.name, skill.description,
                       skill.instructions, skill.priority, skill.active,
                       (SELECT COUNT(*) FROM agent_skill_binding binding
                        WHERE binding.skill_id = skill.id) AS agent_count,
                       (SELECT COUNT(*) FROM skill_invocation invocation
                        WHERE invocation.skill_id = skill.id) AS invocation_count,
                       (SELECT MAX(invocation.started_at) FROM skill_invocation invocation
                        WHERE invocation.skill_id = skill.id) AS last_invoked_at,
                       skill.created_at, skill.updated_at
                FROM skill_config skill
                WHERE skill.id = ?
                """,
                this::mapSkillRow,
                id
        ).stream().findFirst().map(row -> toDetails(row, loadRelations()));
    }

    public boolean keyExists(String key, Long excludedId) {
        String sql = excludedId == null
                ? "SELECT COUNT(*) FROM skill_config WHERE skill_key = ?"
                : "SELECT COUNT(*) FROM skill_config WHERE skill_key = ? AND id <> ?";
        Integer count = excludedId == null
                ? jdbcTemplate.queryForObject(sql, Integer.class, key)
                : jdbcTemplate.queryForObject(sql, Integer.class, key, excludedId);
        return count != null && count > 0;
    }

    public long insert(
            String key,
            String name,
            String description,
            String instructions,
            int priority,
            boolean active
    ) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            var statement = connection.prepareStatement(
                    """
                    INSERT INTO skill_config (
                        skill_key, name, description, instructions, priority, active
                    ) VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    new String[]{"id"}
            );
            statement.setString(1, key);
            statement.setString(2, name);
            statement.setString(3, description);
            statement.setString(4, instructions);
            statement.setInt(5, priority);
            statement.setBoolean(6, active);
            return statement;
        }, keyHolder);
        Number keyValue = keyHolder.getKey();
        if (keyValue == null) {
            throw new IllegalStateException("Skill 创建后未返回 ID");
        }
        return keyValue.longValue();
    }

    public int update(
            long id,
            String key,
            String name,
            String description,
            String instructions,
            int priority,
            boolean active
    ) {
        return jdbcTemplate.update(
                """
                UPDATE skill_config
                SET skill_key = ?, name = ?, description = ?, instructions = ?,
                    priority = ?, active = ?, updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                """,
                key,
                name,
                description,
                instructions,
                priority,
                active,
                id
        );
    }

    public int updateStatus(long id, boolean active) {
        return jdbcTemplate.update(
                "UPDATE skill_config SET active = ?, updated_at = CURRENT_TIMESTAMP(6) WHERE id = ?",
                active,
                id
        );
    }

    public int delete(long id) {
        return jdbcTemplate.update("DELETE FROM skill_config WHERE id = ?", id);
    }

    public List<SkillRuntimeConfig> findActiveByAgentId(long agentId) {
        List<SkillRuntimeRow> rows = jdbcTemplate.query(
                """
                SELECT skill.id, skill.skill_key, skill.name, skill.description,
                       skill.instructions, skill.priority
                FROM skill_config skill
                JOIN agent_skill_binding binding ON binding.skill_id = skill.id
                WHERE binding.agent_id = ? AND skill.active = TRUE
                ORDER BY skill.priority, skill.id
                """,
                (resultSet, rowNumber) -> new SkillRuntimeRow(
                        resultSet.getLong("id"),
                        resultSet.getString("skill_key"),
                        resultSet.getString("name"),
                        resultSet.getString("description"),
                        resultSet.getString("instructions"),
                        resultSet.getInt("priority")
                ),
                agentId
        );
        SkillRelations relations = loadRelations();
        return rows.stream().map(row -> toRuntimeConfig(row, relations)).toList();
    }

    public List<SkillRuntimeConfig> findByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<Long> selectedIds = Set.copyOf(ids);
        List<SkillRuntimeRow> rows = jdbcTemplate.query(
                """
                SELECT id, skill_key, name, description, instructions, priority
                FROM skill_config
                ORDER BY priority, id
                """,
                (resultSet, rowNumber) -> new SkillRuntimeRow(
                        resultSet.getLong("id"),
                        resultSet.getString("skill_key"),
                        resultSet.getString("name"),
                        resultSet.getString("description"),
                        resultSet.getString("instructions"),
                        resultSet.getInt("priority")
                )
        );
        SkillRelations relations = loadRelations();
        return rows.stream()
                .filter(row -> selectedIds.contains(row.id()))
                .map(row -> toRuntimeConfig(row, relations))
                .toList();
    }

    public void replaceRelations(
            long skillId,
            List<String> intentExamples,
            List<String> requiredToolNames,
            List<String> requiredMcpServerKeys
    ) {
        jdbcTemplate.update("DELETE FROM skill_intent_example WHERE skill_id = ?", skillId);
        jdbcTemplate.update("DELETE FROM skill_tool_dependency WHERE skill_id = ?", skillId);
        jdbcTemplate.update("DELETE FROM skill_mcp_dependency WHERE skill_id = ?", skillId);
        for (int index = 0; index < intentExamples.size(); index++) {
            jdbcTemplate.update(
                    "INSERT INTO skill_intent_example (skill_id, example_text, sort_order) VALUES (?, ?, ?)",
                    skillId,
                    intentExamples.get(index),
                    index
            );
        }
        for (String toolName : requiredToolNames) {
            jdbcTemplate.update(
                    "INSERT INTO skill_tool_dependency (skill_id, tool_name) VALUES (?, ?)",
                    skillId,
                    toolName
            );
        }
        for (String serverKey : requiredMcpServerKeys) {
            jdbcTemplate.update(
                    "INSERT INTO skill_mcp_dependency (skill_id, server_key) VALUES (?, ?)",
                    skillId,
                    serverKey
            );
        }
    }

    public List<String> findBoundAgentsMissingTool(long skillId, String toolName) {
        return jdbcTemplate.query(
                """
                SELECT agent.slug
                FROM agent_skill_binding binding
                JOIN agent_config agent ON agent.id = binding.agent_id
                WHERE binding.skill_id = ?
                  AND NOT EXISTS (
                      SELECT 1 FROM agent_tool tool
                      WHERE tool.agent_id = binding.agent_id AND tool.tool_name = ?
                  )
                ORDER BY agent.id
                """,
                (resultSet, rowNumber) -> resultSet.getString("slug"),
                skillId,
                toolName
        );
    }

    public List<String> findBoundAgentsMissingMcpServer(long skillId, String serverKey) {
        return jdbcTemplate.query(
                """
                SELECT agent.slug
                FROM agent_skill_binding binding
                JOIN agent_config agent ON agent.id = binding.agent_id
                WHERE binding.skill_id = ?
                  AND NOT EXISTS (
                      SELECT 1 FROM agent_mcp_server_binding server
                      WHERE server.agent_id = binding.agent_id AND server.server_key = ?
                  )
                ORDER BY agent.id
                """,
                (resultSet, rowNumber) -> resultSet.getString("slug"),
                skillId,
                serverKey
        );
    }

    public List<Long> existingIds() {
        return jdbcTemplate.query(
                "SELECT id FROM skill_config ORDER BY id",
                (resultSet, rowNumber) -> resultSet.getLong("id")
        );
    }

    private SkillRow mapSkillRow(java.sql.ResultSet resultSet, int rowNumber) throws java.sql.SQLException {
        return new SkillRow(
                resultSet.getLong("id"),
                resultSet.getString("skill_key"),
                resultSet.getString("name"),
                resultSet.getString("description"),
                resultSet.getString("instructions"),
                resultSet.getBoolean("active"),
                resultSet.getInt("priority"),
                resultSet.getInt("agent_count"),
                resultSet.getInt("invocation_count"),
                toLocalDateTime(resultSet.getTimestamp("last_invoked_at")),
                toLocalDateTime(resultSet.getTimestamp("created_at")),
                toLocalDateTime(resultSet.getTimestamp("updated_at"))
        );
    }

    private SkillDetails toDetails(SkillRow row, SkillRelations relations) {
        return new SkillDetails(
                row.id(),
                row.key(),
                row.name(),
                row.description(),
                row.instructions(),
                row.priority(),
                relations.intentExamples().getOrDefault(row.id(), List.of()),
                relations.requiredToolNames().getOrDefault(row.id(), List.of()),
                relations.requiredMcpServerKeys().getOrDefault(row.id(), List.of()),
                row.active(),
                row.agentCount(),
                row.invocationCount(),
                row.lastInvokedAt(),
                row.createdAt(),
                row.updatedAt()
        );
    }

    private SkillRuntimeConfig toRuntimeConfig(SkillRuntimeRow row, SkillRelations relations) {
        return new SkillRuntimeConfig(
                row.id(),
                row.key(),
                row.name(),
                row.description(),
                row.instructions(),
                row.priority(),
                relations.intentExamples().getOrDefault(row.id(), List.of()),
                relations.requiredToolNames().getOrDefault(row.id(), List.of()),
                relations.requiredMcpServerKeys().getOrDefault(row.id(), List.of())
        );
    }

    private SkillRelations loadRelations() {
        Map<Long, List<String>> intentExamples = queryRelations(
                "SELECT skill_id, example_text AS relation_value FROM skill_intent_example ORDER BY skill_id, sort_order"
        );
        Map<Long, List<String>> requiredToolNames = queryRelations(
                "SELECT skill_id, tool_name AS relation_value FROM skill_tool_dependency ORDER BY skill_id, tool_name"
        );
        Map<Long, List<String>> requiredMcpServerKeys = queryRelations(
                "SELECT skill_id, server_key AS relation_value FROM skill_mcp_dependency ORDER BY skill_id, server_key"
        );
        return new SkillRelations(intentExamples, requiredToolNames, requiredMcpServerKeys);
    }

    private Map<Long, List<String>> queryRelations(String sql) {
        Map<Long, List<String>> values = new LinkedHashMap<>();
        jdbcTemplate.query(sql, (org.springframework.jdbc.core.RowCallbackHandler) resultSet -> values
                .computeIfAbsent(resultSet.getLong("skill_id"), ignored -> new java.util.ArrayList<>())
                .add(resultSet.getString("relation_value")));
        values.replaceAll((ignored, entries) -> List.copyOf(entries));
        return Map.copyOf(values);
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private record SkillRow(
            long id,
            String key,
            String name,
            String description,
            String instructions,
            boolean active,
            int priority,
            int agentCount,
            int invocationCount,
            LocalDateTime lastInvokedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
    }

    private record SkillRuntimeRow(
            long id,
            String key,
            String name,
            String description,
            String instructions,
            int priority
    ) {
    }

    private record SkillRelations(
            Map<Long, List<String>> intentExamples,
            Map<Long, List<String>> requiredToolNames,
            Map<Long, List<String>> requiredMcpServerKeys
    ) {
    }
}
