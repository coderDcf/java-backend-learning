package com.example.lesson01.agent.management;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AgentControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldManageAgentLifecycle() throws Exception {
        mockMvc.perform(post("/api/agents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "slug": "spring-reviewer",
                                  "name": "Spring 代码审查助手",
                                  "description": "检查 Spring Boot 项目的常见问题",
                                  "systemPrompt": "你是一名严谨的 Spring Boot 代码审查助手。",
                                  "modelName": "qwen3.7-plus",
                                  "active": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value("Agent 已创建"))
                .andExpect(jsonPath("$.data.id").isNumber())
                .andExpect(jsonPath("$.data.slug").value("spring-reviewer"))
                .andExpect(jsonPath("$.data.active").value(true));

        long agentId = findAgentId("spring-reviewer");

        mockMvc.perform(get("/api/agents").param("agentId", String.valueOf(agentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Spring 代码审查助手"));

        mockMvc.perform(put("/api/agents").param("agentId", String.valueOf(agentId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "slug": "spring-reviewer-pro",
                                  "name": "Spring 高级审查助手",
                                  "description": "检查架构和代码质量",
                                  "systemPrompt": "你是一名专注架构与代码质量的 Spring Boot 审查助手。",
                                  "modelName": "qwen3.7-max",
                                  "active": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.slug").value("spring-reviewer-pro"))
                .andExpect(jsonPath("$.data.modelName").value("qwen3.7-max"));

        mockMvc.perform(patch("/api/agents/status").param("agentId", String.valueOf(agentId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "active": false }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Agent 已停用"))
                .andExpect(jsonPath("$.data.active").value(false));

        mockMvc.perform(delete("/api/agents").param("agentId", String.valueOf(agentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Agent 已删除"));

        mockMvc.perform(get("/api/agents").param("agentId", String.valueOf(agentId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Agent 不存在: " + agentId));
    }

    @Test
    void shouldRejectInvalidAndDuplicateSlugs() throws Exception {
        mockMvc.perform(post("/api/agents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "slug": "Invalid Slug",
                                  "name": "无效助手",
                                  "systemPrompt": "测试提示词",
                                  "modelName": "qwen3.7-plus",
                                  "active": true
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Agent 标识只能包含小写字母、数字和单个连字符"));

        mockMvc.perform(post("/api/agents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "slug": "java-learning-assistant",
                                  "name": "重复助手",
                                  "systemPrompt": "测试提示词",
                                  "modelName": "qwen3.7-plus",
                                  "active": true
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Agent 标识已存在: java-learning-assistant"));
    }

    @Test
    void shouldProtectDefaultAgentFromDeletion() throws Exception {
        long agentId = findAgentId("java-learning-assistant");
        mockMvc.perform(delete("/api/agents").param("agentId", String.valueOf(agentId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("默认 Agent 正在承载聊天服务，暂时不能删除"));
    }

    private long findAgentId(String slug) throws Exception {
        String body = mockMvc.perform(get("/api/agents"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        var root = new com.fasterxml.jackson.databind.ObjectMapper().readTree(body);
        for (var agent : root.path("data")) {
            if (slug.equals(agent.path("slug").asText())) {
                return agent.path("id").asLong();
            }
        }
        throw new AssertionError("Agent not found: " + slug);
    }
}
