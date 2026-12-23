package com.example.lesson01.agent.skill;

import com.example.lesson01.agent.runtime.AgentRuntimeConfig;
import com.example.lesson01.agent.tool.ToolRunContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SkillActivationToolCallbackTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldLoadInstructionsAndAuditOnlyWhenCallbackIsInvoked() throws Exception {
        SkillInvocationService invocationService = mock(SkillInvocationService.class);
        SkillRuntimeConfig skill = new SkillRuntimeConfig(
                7L,
                "code-review",
                "代码审查",
                "检查代码质量和风险",
                "先列出高风险问题，再给出修改建议。",
                10,
                List.of("审查这段代码"),
                List.of("explain_lol_term"),
                List.of()
        );
        AgentRuntimeConfig agent = new AgentRuntimeConfig(
                3L,
                "review-agent",
                "审查 Agent",
                "你是代码审查助手。",
                "qwen-plus",
                1200,
                List.of(),
                List.of("explain_lol_term"),
                List.of(),
                List.of(skill)
        );
        SkillActivationToolCallback callback = new SkillActivationToolCallback(
                agent,
                skill,
                invocationService,
                objectMapper
        );
        ToolRunContext runContext = new ToolRunContext(3L, "session-1", "task-1", ignored -> {
        });

        String result = callback.call(
                "{\"reason\":\"用户要求审查代码\"}",
                new ToolContext(Map.of(ToolRunContext.CONTEXT_KEY, runContext))
        );

        assertThat(objectMapper.readTree(result).path("instructions").asText())
                .isEqualTo("先列出高风险问题，再给出修改建议。");
        assertThat(callback.getToolDefinition().description()).contains("审查这段代码");
        verify(invocationService).activate(
                agent,
                skill,
                "session-1",
                "task-1",
                "用户要求审查代码"
        );
    }
}
