package com.example.lesson01.agent.skill;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class SkillRepository {
    private final JdbcTemplate jdbcTemplate;

    public SkillRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<SkillDetails> findAll() {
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
                ORDER BY skill.active DESC, skill.priority, skill.updated_at DESC, skill.id DESC
                """,
                this::mapSkill
        );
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
                this::mapSkill,
                id
        ).stream().findFirst();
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
        return jdbcTemplate.query(
                """
                SELECT skill.id, skill.skill_key, skill.name, skill.description,
                       skill.instructions, skill.priority
                FROM skill_config skill
                JOIN agent_skill_binding binding ON binding.skill_id = skill.id
                WHERE binding.agent_id = ? AND skill.active = TRUE
                ORDER BY skill.priority, skill.id
                """,
                (resultSet, rowNumber) -> new SkillRuntimeConfig(
                        resultSet.getLong("id"),
                        resultSet.getString("skill_key"),
                        resultSet.getString("name"),
                        resultSet.getString("description"),
                        resultSet.getString("instructions"),
                        resultSet.getInt("priority")
                ),
                agentId
        );
    }

    public List<Long> existingIds() {
        return jdbcTemplate.query(
                "SELECT id FROM skill_config ORDER BY id",
                (resultSet, rowNumber) -> resultSet.getLong("id")
        );
    }

    private SkillDetails mapSkill(java.sql.ResultSet resultSet, int rowNumber) throws java.sql.SQLException {
        return new SkillDetails(
                resultSet.getLong("id"),
                resultSet.getString("skill_key"),
                resultSet.getString("name"),
                resultSet.getString("description"),
                resultSet.getString("instructions"),
                resultSet.getInt("priority"),
                resultSet.getBoolean("active"),
                resultSet.getInt("agent_count"),
                resultSet.getInt("invocation_count"),
                toLocalDateTime(resultSet.getTimestamp("last_invoked_at")),
                toLocalDateTime(resultSet.getTimestamp("created_at")),
                toLocalDateTime(resultSet.getTimestamp("updated_at"))
        );
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
