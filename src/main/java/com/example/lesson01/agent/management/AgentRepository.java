package com.example.lesson01.agent.management;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class AgentRepository {
    private static final String SELECT_COLUMNS = """
            id, slug, name, description, system_prompt, model_name,
            active, created_at, updated_at
            """;

    private final JdbcTemplate jdbcTemplate;

    public AgentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<AgentDetails> findAll() {
        return jdbcTemplate.query(
                "SELECT " + SELECT_COLUMNS + " FROM agent_config ORDER BY active DESC, updated_at DESC, id DESC",
                this::mapAgent
        );
    }

    public Optional<AgentDetails> findById(long id) {
        return jdbcTemplate.query(
                "SELECT " + SELECT_COLUMNS + " FROM agent_config WHERE id = ?",
                this::mapAgent,
                id
        ).stream().findFirst();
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
            boolean active
    ) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            var statement = connection.prepareStatement(
                    """
                    INSERT INTO agent_config (
                        slug, name, description, system_prompt, model_name, active
                    ) VALUES (?, ?, ?, ?, ?, ?)
                    """,
                    new String[]{"id"}
            );
            statement.setString(1, slug);
            statement.setString(2, name);
            statement.setString(3, description);
            statement.setString(4, systemPrompt);
            statement.setString(5, modelName);
            statement.setBoolean(6, active);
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
            boolean active
    ) {
        return jdbcTemplate.update(
                """
                UPDATE agent_config
                SET slug = ?, name = ?, description = ?, system_prompt = ?,
                    model_name = ?, active = ?, updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                """,
                slug,
                name,
                description,
                systemPrompt,
                modelName,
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

    public int countReferences(long id) {
        Long count = jdbcTemplate.queryForObject(
                """
                SELECT
                    (SELECT COUNT(*) FROM conversation WHERE agent_id = ?) +
                    (SELECT COUNT(*) FROM agent_skill WHERE agent_id = ?) +
                    (SELECT COUNT(*) FROM mcp_server WHERE agent_id = ?) +
                    (SELECT COUNT(*) FROM evaluation_run WHERE agent_id = ?)
                """,
                Long.class,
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
                resultSet.getBoolean("active"),
                toLocalDateTime(resultSet.getTimestamp("created_at")),
                toLocalDateTime(resultSet.getTimestamp("updated_at"))
        );
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
