package com.example.lesson01.agent.skill;

import com.example.lesson01.agent.runtime.AgentRuntimeService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SkillControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AgentRuntimeService agentRuntimeService;

    @Autowired
    private SkillInvocationService skillInvocationService;

    @Test
    void shouldManageReusableSkillAndAgentBindingLifecycle() throws Exception {
        String token = UUID.randomUUID().toString().substring(0, 8);
        long skillId = createSkill("code-review-" + token, "代码审查", 20);

        mockMvc.perform(put("/api/skills").param("skillId", String.valueOf(skillId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "key": "architecture-review-%s",
                                  "name": "架构审查",
                                  "description": "检查架构边界和依赖方向",
                                  "instructions": "先识别模块边界，再列出高风险依赖并给出修复建议。",
                                  "priority": 10,
                                  "active": true
                                }
                                """.formatted(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("架构审查"))
                .andExpect(jsonPath("$.data.priority").value(10));

        long agentId = createAgent("skill-agent-" + token, skillId);
        assertThat(agentRuntimeService.requireActive(agentId).skills())
                .extracting(SkillRuntimeConfig::id)
                .containsExactly(skillId);

        mockMvc.perform(get("/api/skills").param("skillId", String.valueOf(skillId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.agentCount").value(1));

        mockMvc.perform(delete("/api/skills").param("skillId", String.valueOf(skillId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Skill 已绑定 Agent，请先解除绑定"));

        mockMvc.perform(patch("/api/skills/status").param("skillId", String.valueOf(skillId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));
        assertThat(agentRuntimeService.requireActive(agentId).skills()).isEmpty();

        updateAgentWithoutSkills(agentId, token);
        mockMvc.perform(delete("/api/skills").param("skillId", String.valueOf(skillId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Skill 已删除"));
        mockMvc.perform(delete("/api/agents").param("agentId", String.valueOf(agentId)))
                .andExpect(status().isOk());
    }

    @Test
    void shouldBindMultipleSkillsToOneAgent() throws Exception {
        String token = UUID.randomUUID().toString().substring(0, 8);
        long firstSkillId = createSkill("first-skill-" + token, "第一能力", 30);
        long secondSkillId = createSkill("second-skill-" + token, "第二能力", 5);

        String response = mockMvc.perform(post("/api/agents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(agentJson("multi-skill-agent-" + token, firstSkillId + "," + secondSkillId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.skillIds.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        long agentId = objectMapper.readTree(response).path("data").path("id").asLong();

        assertThat(agentRuntimeService.requireActive(agentId).skills())
                .extracting(SkillRuntimeConfig::id)
                .containsExactly(secondSkillId, firstSkillId);

        String taskId = "task-skill-invocation-" + token;
        MvcResult result = mockMvc.perform(post("/api/agents/messages")
                        .param("agentId", String.valueOf(agentId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sessionId": "session-skill-invocation-%s",
                                  "taskId": "%s",
                                  "message": "请使用第一能力处理这个请求"
                                }
                                """.formatted(token, taskId)))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(result)).andExpect(status().isOk());

        var runtimeAgent = agentRuntimeService.requireActive(agentId);
        SkillRuntimeConfig firstSkill = runtimeAgent.skills().stream()
                .filter(skill -> skill.id() == firstSkillId)
                .findFirst()
                .orElseThrow();
        String failedTaskId = "task-skill-failed-" + token;
        skillInvocationService.activate(
                runtimeAgent,
                firstSkill,
                "session-skill-failed-" + token,
                failedTaskId,
                "测试失败结算"
        );
        skillInvocationService.fail(agentId, failedTaskId, new IllegalStateException("模拟模型失败"));
        String cancelledTaskId = "task-skill-cancelled-" + token;
        skillInvocationService.activate(
                runtimeAgent,
                firstSkill,
                "session-skill-cancelled-" + token,
                cancelledTaskId,
                "测试取消结算"
        );
        skillInvocationService.cancel(agentId, cancelledTaskId);

        mockMvc.perform(get("/api/skills/invocations").param("skillId", String.valueOf(firstSkillId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[*].status", hasItems("SUCCESS", "FAILED", "CANCELLED")))
                .andExpect(jsonPath("$.data[0].agentId").value(agentId))
                .andExpect(jsonPath("$.data[0].modelName").value("qwen3.7-plus"))
                .andExpect(jsonPath("$.data[0].activationSource").value("MODEL_TOOL_CALL"))
                .andExpect(jsonPath("$.data[0].activationReason").isNotEmpty());

        mockMvc.perform(get("/api/skills/invocations").param("skillId", String.valueOf(secondSkillId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(get("/api/skills").param("skillId", String.valueOf(firstSkillId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invocationCount").value(3))
                .andExpect(jsonPath("$.data.lastInvokedAt").isString());

        mockMvc.perform(put("/api/agents").param("agentId", String.valueOf(agentId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(agentJson("multi-skill-agent-" + token, "")))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/skills").param("skillId", String.valueOf(firstSkillId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Skill 已有调用记录，不能删除"));
    }

    @Test
    void shouldRequireSkillDependenciesWhenBindingAgent() throws Exception {
        String token = UUID.randomUUID().toString().substring(0, 8);
        String response = mockMvc.perform(post("/api/skills")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "key": "tool-dependent-%s",
                                  "name": "工具依赖能力",
                                  "description": "仅在需要术语解释时激活",
                                  "instructions": "调用术语解释工具后再组织答案。",
                                  "intentExamples": ["解释这个术语"],
                                  "requiredToolNames": ["explain_lol_term"],
                                  "requiredMcpServerKeys": [],
                                  "priority": 20,
                                  "active": true
                                }
                                """.formatted(token)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.intentExamples[0]").value("解释这个术语"))
                .andExpect(jsonPath("$.data.requiredToolNames[0]").value("explain_lol_term"))
                .andReturn().getResponse().getContentAsString();
        long skillId = objectMapper.readTree(response).path("data").path("id").asLong();

        mockMvc.perform(post("/api/agents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(agentJson("missing-tool-agent-" + token, Long.toString(skillId))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Skill 工具依赖能力 缺少必需工具: [explain_lol_term]"));

        String agentWithTool = agentJson("tool-ready-agent-" + token, Long.toString(skillId))
                .replace("\"toolNames\": []", "\"toolNames\": [\"explain_lol_term\"]");
        mockMvc.perform(post("/api/agents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(agentWithTool))
                .andExpect(status().isCreated());
    }

    private long createSkill(String key, String name, int priority) throws Exception {
        String response = mockMvc.perform(post("/api/skills")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "key": "%s",
                                  "name": "%s",
                                  "description": "用于验证可复用 Skill",
                                  "instructions": "先确认目标，再按步骤执行并输出结论。",
                                  "priority": %d,
                                  "active": true
                                }
                                """.formatted(key, name, priority)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private long createAgent(String slug, long skillId) throws Exception {
        String response = mockMvc.perform(post("/api/agents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(agentJson(slug, Long.toString(skillId))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.skillIds[0]").value(skillId))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private void updateAgentWithoutSkills(long agentId, String token) throws Exception {
        mockMvc.perform(put("/api/agents").param("agentId", String.valueOf(agentId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(agentJson("skill-agent-" + token, "")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.skillIds.length()").value(0));
    }

    private String agentJson(String slug, String skillIds) {
        return """
                {
                  "slug": "%s",
                  "name": "Skill 测试 Agent",
                  "description": "验证 Skill 绑定",
                  "systemPrompt": "你是测试 Agent。",
                  "modelName": "qwen3.7-plus",
                  "ragContextTokenBudget": 1200,
                  "knowledgeBaseIds": [],
                  "toolNames": [],
                  "skillIds": [%s],
                  "active": true
                }
                """.formatted(slug, skillIds);
    }
}
