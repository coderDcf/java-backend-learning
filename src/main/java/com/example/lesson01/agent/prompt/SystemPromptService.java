package com.example.lesson01.agent.prompt;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class SystemPromptService {
    private static final String AGENT_SLUG = "java-learning-assistant";

    private final JdbcTemplate jdbcTemplate;

    public SystemPromptService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public SystemPromptSettings getSettings() {
        List<SystemPromptSettings> settings = jdbcTemplate.query(
                "SELECT system_prompt, updated_at FROM agent_config WHERE slug = ?",
                (resultSet, rowNumber) -> new SystemPromptSettings(
                        resultSet.getString("system_prompt"),
                        toLocalDateTime(resultSet.getTimestamp("updated_at"))
                ),
                AGENT_SLUG
        );
        if (settings.isEmpty()) {
            throw new IllegalStateException("未找到学习助手配置: " + AGENT_SLUG);
        }
        return settings.getFirst();
    }

    public String currentPrompt() {
        return getSettings().systemPrompt();
    }

    @Transactional
    public SystemPromptSettings updatePrompt(String systemPrompt) {
        String normalizedPrompt = systemPrompt.strip();
        int updatedRows = jdbcTemplate.update(
                """
                UPDATE agent_config
                SET system_prompt = ?, updated_at = CURRENT_TIMESTAMP(6)
                WHERE slug = ?
                """,
                normalizedPrompt,
                AGENT_SLUG
        );
        if (updatedRows == 0) {
            throw new IllegalStateException("未找到学习助手配置: " + AGENT_SLUG);
        }
        return getSettings();
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
