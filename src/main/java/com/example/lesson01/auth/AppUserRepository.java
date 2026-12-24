package com.example.lesson01.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class AppUserRepository {
    private final JdbcTemplate jdbcTemplate;

    public AppUserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<AppUser> findByUsername(String username) {
        List<AppUser> users = jdbcTemplate.query(
                """
                SELECT id, username, password_hash, display_name, role, enabled
                FROM app_user
                WHERE LOWER(username) = LOWER(?)
                """,
                (resultSet, rowNumber) -> new AppUser(
                        resultSet.getLong("id"),
                        resultSet.getString("username"),
                        resultSet.getString("password_hash"),
                        resultSet.getString("display_name"),
                        resultSet.getString("role"),
                        resultSet.getBoolean("enabled")
                ),
                username
        );
        return users.stream().findFirst();
    }

    public long count() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM app_user", Long.class);
        return count == null ? 0 : count;
    }

    public void create(String username, String passwordHash, String displayName, String role) {
        jdbcTemplate.update(
                """
                INSERT INTO app_user (username, password_hash, display_name, role)
                VALUES (?, ?, ?, ?)
                """,
                username,
                passwordHash,
                displayName,
                role
        );
    }

    public void assignUnownedChatConversations(long userId) {
        jdbcTemplate.update(
                "UPDATE conversation SET user_id = ? WHERE user_id IS NULL AND source_type = 'CHAT'",
                userId
        );
    }
}
