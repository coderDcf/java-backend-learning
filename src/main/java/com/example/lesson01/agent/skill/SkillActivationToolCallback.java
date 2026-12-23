package com.example.lesson01.agent.skill;

import com.example.lesson01.agent.runtime.AgentRuntimeConfig;
import com.example.lesson01.agent.tool.ToolRunContext;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

final class SkillActivationToolCallback implements ToolCallback {
    private static final String INPUT_SCHEMA = """
            {
              "type": "object",
              "properties": {
                "reason": {
                  "type": "string",
                  "description": "说明当前用户意图为什么需要这个 Skill"
                }
              },
              "required": ["reason"],
              "additionalProperties": false
            }
            """;

    private final AgentRuntimeConfig agent;
    private final SkillRuntimeConfig skill;
    private final SkillInvocationService invocationService;
    private final ObjectMapper objectMapper;
    private final ToolDefinition definition;

    SkillActivationToolCallback(
            AgentRuntimeConfig agent,
            SkillRuntimeConfig skill,
            SkillInvocationService invocationService,
            ObjectMapper objectMapper
    ) {
        this.agent = agent;
        this.skill = skill;
        this.invocationService = invocationService;
        this.objectMapper = objectMapper;
        this.definition = DefaultToolDefinition.builder()
                .name(toolName(skill))
                .description(description(skill))
                .inputSchema(INPUT_SCHEMA)
                .build();
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return definition;
    }

    @Override
    public String call(String toolInput) {
        throw new IllegalStateException("Skill 激活缺少运行上下文");
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        ToolRunContext runContext = ToolRunContext.from(toolContext);
        if (runContext.agentId() != agent.id()) {
            throw new IllegalStateException("Skill 激活的 Agent 上下文不匹配");
        }
        String reason = activationReason(toolInput);
        invocationService.activate(
                agent,
                skill,
                runContext.sessionId(),
                runContext.taskId(),
                reason
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("activated", true);
        result.put("skillKey", skill.key());
        result.put("skillName", skill.name());
        result.put("instructions", skill.instructions());
        result.put("requiredTools", skill.requiredToolNames());
        result.put("requiredMcpServers", skill.requiredMcpServerKeys());
        try {
            return objectMapper.writeValueAsString(result);
        }
        catch (JsonProcessingException error) {
            throw new IllegalStateException("Skill 激活结果序列化失败", error);
        }
    }

    static String toolName(SkillRuntimeConfig skill) {
        return "activate_skill_" + skill.key().replace('-', '_');
    }

    private static String description(SkillRuntimeConfig skill) {
        StringBuilder value = new StringBuilder()
                .append("按需激活 Skill ‘")
                .append(skill.name())
                .append("’。仅当用户意图符合其用途时调用。用途：")
                .append(skill.description());
        if (!skill.intentExamples().isEmpty()) {
            value.append("。典型请求：").append(skill.intentExamples().stream()
                    .limit(5)
                    .collect(Collectors.joining("；")));
        }
        String description = value.toString();
        return description.length() <= 2000 ? description : description.substring(0, 2000);
    }

    private String activationReason(String toolInput) {
        try {
            JsonNode root = objectMapper.readTree(toolInput);
            String reason = root.path("reason").asText("").strip();
            return reason.isEmpty() ? "模型按需激活" : reason;
        }
        catch (JsonProcessingException error) {
            throw new IllegalArgumentException("Skill 激活参数不是有效 JSON", error);
        }
    }
}
