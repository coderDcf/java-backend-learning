package com.example.lesson01.agent.skill;

import com.example.lesson01.agent.runtime.AgentRuntimeConfig;
import com.example.lesson01.agent.tool.ToolDefinitionDetails;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Component
public class SkillToolRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger(SkillToolRegistry.class);

    private final SkillInvocationService invocationService;
    private final ObjectMapper objectMapper;

    public SkillToolRegistry(SkillInvocationService invocationService, ObjectMapper objectMapper) {
        this.invocationService = invocationService;
        this.objectMapper = objectMapper;
    }

    public List<ToolCallback> callbacks(AgentRuntimeConfig agent) {
        return agent.skills().stream()
                .filter(skill -> dependenciesAvailable(agent, skill))
                .map(skill -> new SkillActivationToolCallback(agent, skill, invocationService, objectMapper))
                .map(ToolCallback.class::cast)
                .toList();
    }

    public List<ToolDefinitionDetails> definitions(AgentRuntimeConfig agent) {
        return callbacks(agent).stream()
                .map(ToolCallback::getToolDefinition)
                .map(definition -> new ToolDefinitionDetails(
                        definition.name(),
                        definition.description(),
                        "SKILL",
                        definition.inputSchema()
                ))
                .toList();
    }

    public Optional<ToolCallback> matchingCallback(AgentRuntimeConfig agent, String userMessage) {
        String normalizedMessage = normalize(userMessage);
        if (normalizedMessage.isEmpty()) {
            return Optional.empty();
        }
        return callbacks(agent).stream()
                .filter(callback -> matches(agent, callback, normalizedMessage))
                .findFirst();
    }

    private boolean matches(
            AgentRuntimeConfig agent,
            ToolCallback callback,
            String normalizedMessage
    ) {
        return agent.skills().stream()
                .filter(skill -> SkillActivationToolCallback.toolName(skill)
                        .equals(callback.getToolDefinition().name()))
                .anyMatch(skill -> normalizedMessage.contains(normalize(skill.key()))
                        || normalizedMessage.contains(normalize(skill.name()))
                        || skill.intentExamples().stream()
                        .map(this::normalize)
                        .anyMatch(example -> !example.isEmpty() && normalizedMessage.contains(example)));
    }

    private boolean dependenciesAvailable(AgentRuntimeConfig agent, SkillRuntimeConfig skill) {
        List<String> missingTools = skill.requiredToolNames().stream()
                .filter(toolName -> !agent.toolNames().contains(toolName))
                .toList();
        List<String> missingMcpServers = skill.requiredMcpServerKeys().stream()
                .filter(serverKey -> !agent.mcpServerKeys().contains(serverKey))
                .toList();
        if (missingTools.isEmpty() && missingMcpServers.isEmpty()) {
            return true;
        }
        LOGGER.warn(
                "Skill 依赖未满足，已跳过运行时注册: agentId={}, skillKey={}, missingTools={}, missingMcpServers={}",
                agent.id(),
                skill.key(),
                missingTools,
                missingMcpServers
        );
        return false;
    }

    private String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }
}
