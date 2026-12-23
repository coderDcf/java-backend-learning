package com.example.lesson01.agent.mcp;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public class McpServerRepository {
    private static final String SELECT = """
            SELECT server.id, server.server_key, server.name, server.endpoint,
                   server.transport, server.auth_type, server.credential_ref, server.enabled,
                   (SELECT COUNT(*) FROM agent_mcp_server_binding binding
                    WHERE binding.server_key = server.server_key) AS agent_count,
                   server.created_at, server.updated_at
            FROM mcp_server_config server
            """;

    private final JdbcTemplate jdbcTemplate;

    public McpServerRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<McpServerConfig> findAll() {
        return jdbcTemplate.query(
                SELECT + " ORDER BY server.enabled DESC, server.updated_at DESC, server.id DESC",
                this::map
        );
    }

    public Optional<McpServerConfig> findById(long id) {
        return jdbcTemplate.query(SELECT + " WHERE server.id = ?", this::map, id)
                .stream()
                .findFirst();
    }

    public Optional<McpServerConfig> findByKey(String key) {
        return jdbcTemplate.query(SELECT + " WHERE server.server_key = ?", this::map, key)
                .stream()
                .findFirst();
    }

    public boolean keyExists(String key) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mcp_server_config WHERE server_key = ?",
                Integer.class,
                key
        );
        return count != null && count > 0;
    }

    public long insert(
            String key,
            String name,
            String endpoint,
            String transport,
            String authType,
            String credentialRef,
            boolean enabled
    ) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            var statement = connection.prepareStatement(
                    """
                    INSERT INTO mcp_server_config (
                        server_key, name, endpoint, transport, auth_type, credential_ref, enabled
                    ) VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    new String[]{"id"}
            );
            statement.setString(1, key);
            statement.setString(2, name);
            statement.setString(3, endpoint);
            statement.setString(4, transport);
            statement.setString(5, authType);
            statement.setString(6, credentialRef);
            statement.setBoolean(7, enabled);
            return statement;
        }, keyHolder);
        Number value = keyHolder.getKey();
        if (value == null) {
            throw new IllegalStateException("MCP 服务创建后未返回 ID");
        }
        return value.longValue();
    }

    public int update(
            long id,
            String name,
            String endpoint,
            String transport,
            String authType,
            String credentialRef,
            boolean enabled
    ) {
        return jdbcTemplate.update(
                """
                UPDATE mcp_server_config
                SET name = ?, endpoint = ?, transport = ?, auth_type = ?,
                    credential_ref = ?, enabled = ?, updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                """,
                name,
                endpoint,
                transport,
                authType,
                credentialRef,
                enabled,
                id
        );
    }

    public int updateStatus(long id, boolean enabled) {
        return jdbcTemplate.update(
                "UPDATE mcp_server_config SET enabled = ?, updated_at = CURRENT_TIMESTAMP(6) WHERE id = ?",
                enabled,
                id
        );
    }

    public int delete(long id) {
        return jdbcTemplate.update("DELETE FROM mcp_server_config WHERE id = ?", id);
    }

    private McpServerConfig map(java.sql.ResultSet resultSet, int rowNumber) throws java.sql.SQLException {
        return new McpServerConfig(
                resultSet.getLong("id"),
                resultSet.getString("server_key"),
                resultSet.getString("name"),
                resultSet.getString("endpoint"),
                resultSet.getString("transport"),
                resultSet.getString("auth_type"),
                resultSet.getString("credential_ref"),
                resultSet.getBoolean("enabled"),
                resultSet.getInt("agent_count"),
                toLocalDateTime(resultSet.getTimestamp("created_at")),
                toLocalDateTime(resultSet.getTimestamp("updated_at"))
        );
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
