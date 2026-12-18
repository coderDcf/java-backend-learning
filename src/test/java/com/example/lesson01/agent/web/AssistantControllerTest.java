package com.example.lesson01.agent.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AssistantControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldReportStubProviderStatus() throws Exception {
        mockMvc.perform(get("/api/assistant/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.provider").value("stub"))
                .andExpect(jsonPath("$.data.configured").value(true));
    }

    @Test
    void shouldStreamAssistantReply() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/assistant/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sessionId": "session-test-0001",
                                  "taskId": "task-test-0001",
                                  "message": "什么是依赖注入？"
                                }
                                """))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(content().string(containsString("message.delta")))
                .andExpect(content().string(containsString("message.completed")))
                .andExpect(content().string(containsString("session-test-0001")))
                .andExpect(content().string(containsString("task-test-0001")));

        MvcResult continuedResult = mockMvc.perform(post("/api/assistant/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sessionId": "session-test-0001",
                                  "taskId": "task-test-0001-next",
                                  "message": "请继续说明"
                                }
                                """))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(continuedResult))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("task-test-0001-next")));

        mockMvc.perform(get("/api/assistant/sessions/session-test-0001/messages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].role").value("USER"))
                .andExpect(jsonPath("$.data[0].taskId").value("task-test-0001"))
                .andExpect(jsonPath("$.data[1].role").value("ASSISTANT"))
                .andExpect(jsonPath("$.data[1].taskId").value("task-test-0001"))
                .andExpect(jsonPath("$.data[2].taskId").value("task-test-0001-next"))
                .andExpect(jsonPath("$.data[3].taskId").value("task-test-0001-next"))
                .andExpect(jsonPath("$.data[3].content").value("本地对话链路已经接通。你刚才的问题是：“请继续说明”。当前请求携带了 3 条会话消息。"));

        mockMvc.perform(get("/api/assistant/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].sessionId").value("session-test-0001"))
                .andExpect(jsonPath("$.data[0].messageCount").value(4));
    }

    @Test
    void shouldRejectBlankMessage() throws Exception {
        mockMvc.perform(post("/api/assistant/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sessionId": "session-test-0002",
                                  "taskId": "task-test-0002",
                                  "message": " "
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("消息不能为空"));
    }

    @Test
    void shouldListStubModels() throws Exception {
        mockMvc.perform(get("/api/assistant/models"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentModel").isString())
                .andExpect(jsonPath("$.data.models").isArray())
                .andExpect(jsonPath("$.data.models[0].id").isString());
    }

    @Test
    void shouldSelectAvailableModel() throws Exception {
        mockMvc.perform(put("/api/assistant/model")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "model": "qwen3.7-max"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("模型已切换"))
                .andExpect(jsonPath("$.data.model").value("qwen3.7-max"));
    }

    @Test
    void shouldRejectUnavailableModel() throws Exception {
        mockMvc.perform(put("/api/assistant/model")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "model": "wan2.7-image"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("当前 Token Plan 不支持模型: wan2.7-image"));
    }
}
