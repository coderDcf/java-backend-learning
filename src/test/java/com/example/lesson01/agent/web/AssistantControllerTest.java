package com.example.lesson01.agent.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import com.example.lesson01.agent.runtime.ActiveGenerationRegistry;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ActiveGenerationRegistry activeGenerationRegistry;

    @Test
    void shouldCancelTheRequestedActiveGeneration() throws Exception {
        String sessionId = "session-cancel-test-0001";
        String taskId = "task-cancel-test-0001";
        jdbcTemplate.update(
                """
                INSERT INTO conversation (user_id, agent_id, session_id, title, source_type)
                VALUES (1, 1, ?, '终止测试', 'CHAT')
                """,
                sessionId
        );
        ActiveGenerationRegistry.ActiveGeneration generation = activeGenerationRegistry.register(
                1L,
                sessionId,
                taskId
        );
        AtomicBoolean modelCancelled = new AtomicBoolean();
        Disposable subscription = Flux.never()
                .doOnCancel(() -> modelCancelled.set(true))
                .takeUntilOther(generation.cancellationSignal())
                .subscribe();
        try {
            mockMvc.perform(post("/api/agents/messages/cancel")
                            .param("agentId", "1")
                            .param("sessionId", sessionId)
                            .param("taskId", taskId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").value(true))
                    .andExpect(jsonPath("$.message").value("已终止回答生成"));

            assertThat(modelCancelled).isTrue();

            mockMvc.perform(post("/api/agents/messages/cancel")
                            .param("agentId", "1")
                            .param("sessionId", sessionId)
                            .param("taskId", taskId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").value(false));
        }
        finally {
            generation.close();
            subscription.dispose();
        }
    }

    @Test
    void shouldReportStubProviderStatus() throws Exception {
        mockMvc.perform(get("/api/agents/status").param("agentId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.provider").value("stub"))
                .andExpect(jsonPath("$.data.configured").value(true));
    }

    @Test
    void shouldListAvailableModelsForAgentEditor() throws Exception {
        mockMvc.perform(get("/api/assistant/models"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data[0].id").isString())
                .andExpect(jsonPath("$.data[0].provider").isString())
                .andExpect(jsonPath("$.data[0].profile").isString());
    }

    @Test
    void shouldIsolateRuntimeConfigurationAndSessionsByAgent() throws Exception {
        jdbcTemplate.update(
                """
                INSERT INTO agent_config (
                    slug, name, description, system_prompt, model_name, active
                ) VALUES (?, ?, ?, ?, ?, ?)
                """,
                "runtime-isolation-agent",
                "运行时隔离助手",
                "验证多 Agent 会话隔离",
                "你是用于验证隔离性的测试助手。",
                "qwen3.7-max",
                true
        );
        long agentId = jdbcTemplate.queryForObject(
                "SELECT id FROM agent_config WHERE slug = ?",
                Long.class,
                "runtime-isolation-agent"
        );

        mockMvc.perform(get("/api/agents/status").param("agentId", String.valueOf(agentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.model").value("qwen3.7-max"));

        MvcResult result = mockMvc.perform(post("/api/agents/messages")
                        .param("agentId", String.valueOf(agentId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sessionId": "session-agent-isolation-0001",
                                  "taskId": "task-agent-isolation-0001",
                                  "message": "验证 Agent 会话隔离"
                                }
                                """))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(result)).andExpect(status().isOk());

        mockMvc.perform(get("/api/agents/sessions/messages")
                        .param("agentId", String.valueOf(agentId))
                        .param("sessionId", "session-agent-isolation-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[1].reasoning.model").value("qwen3.7-max"));

        mockMvc.perform(get("/api/agents/sessions/messages")
                        .param("agentId", "1")
                        .param("sessionId", "session-agent-isolation-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(delete("/api/agents/sessions")
                        .param("agentId", "1")
                        .param("sessionId", "session-agent-isolation-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("会话不存在或已删除"));

        mockMvc.perform(get("/api/agents/sessions/messages")
                        .param("agentId", String.valueOf(agentId))
                        .param("sessionId", "session-agent-isolation-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    void shouldRejectChatForInactiveAgent() throws Exception {
        jdbcTemplate.update(
                """
                INSERT INTO agent_config (
                    slug, name, system_prompt, model_name, active
                ) VALUES (?, ?, ?, ?, ?)
                """,
                "inactive-runtime-agent",
                "停用助手",
                "你是一个停用的测试助手。",
                "qwen3.7-plus",
                false
        );
        long agentId = jdbcTemplate.queryForObject(
                "SELECT id FROM agent_config WHERE slug = ?",
                Long.class,
                "inactive-runtime-agent"
        );

        mockMvc.perform(post("/api/agents/messages")
                        .param("agentId", String.valueOf(agentId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sessionId": "session-inactive-agent-0001",
                                  "taskId": "task-inactive-agent-0001",
                                  "message": "这条消息不应执行"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Agent 已停用，不能发起对话"));
    }

    @Test
    void shouldListRegisteredTools() throws Exception {
        mockMvc.perform(get("/api/agents/tools").param("agentId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].name").isString())
                .andExpect(jsonPath("$.data[0].description").isNotEmpty())
                .andExpect(jsonPath("$.data[0].sourceType").value("LOCAL"))
                .andExpect(jsonPath("$.data[0].inputSchema").isNotEmpty());
    }

    @Test
    void shouldOnlyExposeAndExecuteToolsBoundToAgent() throws Exception {
        jdbcTemplate.update(
                """
                INSERT INTO agent_config (slug, name, system_prompt, model_name, active)
                VALUES (?, ?, ?, ?, TRUE)
                """,
                "tool-binding-agent",
                "工具绑定助手",
                "你是工具绑定测试助手。",
                "qwen3.7-plus"
        );
        long agentId = jdbcTemplate.queryForObject(
                "SELECT id FROM agent_config WHERE slug = ?",
                Long.class,
                "tool-binding-agent"
        );
        jdbcTemplate.update(
                "INSERT INTO agent_tool (agent_id, tool_name) VALUES (?, ?)",
                agentId,
                "explain_lol_term"
        );

        mockMvc.perform(get("/api/agents/tools").param("agentId", String.valueOf(agentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].name").value("explain_lol_term"));

        MvcResult unboundResult = mockMvc.perform(post("/api/agents/messages")
                        .param("agentId", String.valueOf(agentId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sessionId": "session-unbound-tool-0001",
                                  "taskId": "task-unbound-tool-0001",
                                  "message": "英雄联盟怎么玩，获胜条件是什么？"
                                }
                                """))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(unboundResult))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("tool.started"))));

        MvcResult boundResult = mockMvc.perform(post("/api/agents/messages")
                        .param("agentId", String.valueOf(agentId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sessionId": "session-bound-tool-0001",
                                  "taskId": "task-bound-tool-0001",
                                  "message": "什么是 Gank？"
                                }
                                """))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(boundResult))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("tool.started")))
                .andExpect(content().string(containsString("explain_lol_term")));
    }

    @Test
    void shouldStreamAssistantReply() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/agents/messages").param("agentId", "1")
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
                .andExpect(content().string(containsString("message.reasoning.delta")))
                .andExpect(content().string(containsString("message.reasoning")))
                .andExpect(content().string(containsString("message.completed")))
                .andExpect(content().string(containsString("session-test-0001")))
                .andExpect(content().string(containsString("task-test-0001")));

        MvcResult continuedResult = mockMvc.perform(post("/api/agents/messages").param("agentId", "1")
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

        mockMvc.perform(get("/api/agents/sessions/messages")
                        .param("agentId", "1")
                        .param("sessionId", "session-test-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4))
                .andExpect(jsonPath("$.data[0].role").value("USER"))
                .andExpect(jsonPath("$.data[0].taskId").value("task-test-0001"))
                .andExpect(jsonPath("$.data[1].role").value("ASSISTANT"))
                .andExpect(jsonPath("$.data[1].taskId").value("task-test-0001"))
                .andExpect(jsonPath("$.data[1].reasoning.summary").isNotEmpty())
                .andExpect(jsonPath("$.data[1].reasoning.content").isNotEmpty())
                .andExpect(jsonPath("$.data[1].reasoning.steps").isArray())
                .andExpect(jsonPath("$.data[1].reasoning.model").isString())
                .andExpect(jsonPath("$.data[1].reasoning.durationMs").isNumber())
                .andExpect(jsonPath("$.data[1].reasoning.citationCount").value(0))
                .andExpect(jsonPath("$.data[1].reasoning.toolCount").value(0))
                .andExpect(jsonPath("$.data[2].taskId").value("task-test-0001-next"))
                .andExpect(jsonPath("$.data[3].taskId").value("task-test-0001-next"))
                .andExpect(jsonPath("$.data[3].content").value("本地对话链路已经接通。你刚才的问题是：“请继续说明”。当前请求携带了 3 条会话消息。"));

        mockMvc.perform(get("/api/agents/sessions").param("agentId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].sessionId").value("session-test-0001"))
                .andExpect(jsonPath("$.data.items[0].messageCount").value(4))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(20));
    }

    @Test
    void shouldPaginateConversationTitlesTwentyAtATime() throws Exception {
        jdbcTemplate.update(
                """
                INSERT INTO agent_config (slug, name, system_prompt, model_name, active)
                VALUES (?, ?, ?, ?, TRUE)
                """,
                "session-pagination-agent",
                "会话分页助手",
                "你是会话分页测试助手。",
                "qwen3.7-plus"
        );
        long agentId = jdbcTemplate.queryForObject(
                "SELECT id FROM agent_config WHERE slug = ?",
                Long.class,
                "session-pagination-agent"
        );
        for (int index = 1; index <= 21; index++) {
            jdbcTemplate.update(
                    "INSERT INTO conversation (user_id, agent_id, session_id, title) VALUES (1, ?, ?, ?)",
                    agentId,
                    "session-page-" + String.format("%04d", index),
                    "会话标题 " + index
            );
        }

        mockMvc.perform(get("/api/agents/sessions")
                        .param("agentId", String.valueOf(agentId))
                        .param("page", "1")
                        .param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(20))
                .andExpect(jsonPath("$.data.items[0].title").isString())
                .andExpect(jsonPath("$.data.items[0].lastMessage").doesNotExist())
                .andExpect(jsonPath("$.data.hasMore").value(true));

        mockMvc.perform(get("/api/agents/sessions")
                        .param("agentId", String.valueOf(agentId))
                        .param("page", "2")
                        .param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.hasMore").value(false));
    }

    @Test
    void shouldRejectBlankMessage() throws Exception {
        mockMvc.perform(post("/api/agents/messages").param("agentId", "1")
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
    void shouldPhysicallyDeleteConversation() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/agents/messages").param("agentId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sessionId": "session-delete-0001",
                                  "taskId": "task-delete-0001",
                                  "message": "准备删除的会话"
                                }
                                """))
                .andExpect(request().asyncStarted())
                .andReturn();
        mockMvc.perform(asyncDispatch(result)).andExpect(status().isOk());

        mockMvc.perform(delete("/api/agents/sessions")
                        .param("agentId", "1")
                        .param("sessionId", "session-delete-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("会话已删除"));

        mockMvc.perform(get("/api/agents/sessions/messages")
                        .param("agentId", "1")
                        .param("sessionId", "session-delete-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void shouldStreamLocalToolLifecycle() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/agents/messages").param("agentId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sessionId": "session-tool-0001",
                                  "taskId": "task-tool-0001",
                                  "message": "英雄联盟怎么玩，获胜条件是什么？"
                                }
                                """))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("tool.started")))
                .andExpect(content().string(containsString("tool.completed")))
                .andExpect(content().string(containsString("get_league_of_legends_overview")))
                .andExpect(content().string(containsString("\"sourceType\":\"LOCAL\"")))
                .andExpect(content().string(containsString("\"status\":\"SUCCESS\"")))
                .andExpect(content().string(containsString("\"request\":\"{}\"")))
                .andExpect(content().string(containsString("\"durationMs\":")))
                .andExpect(content().string(containsString("召唤师峡谷")))
                .andExpect(content().string(containsString("message.completed")));

        mockMvc.perform(get("/api/agents/sessions/messages")
                        .param("agentId", "1")
                        .param("sessionId", "session-tool-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[1].role").value("ASSISTANT"))
                .andExpect(jsonPath("$.data[1].tools.length()").value(1))
                .andExpect(jsonPath("$.data[1].tools[0].name").value("get_league_of_legends_overview"))
                .andExpect(jsonPath("$.data[1].tools[0].sourceType").value("LOCAL"))
                .andExpect(jsonPath("$.data[1].tools[0].status").value("SUCCESS"))
                .andExpect(jsonPath("$.data[1].tools[0].request").value("{}"))
                .andExpect(jsonPath("$.data[1].tools[0].response").value(containsString("召唤师峡谷")))
                .andExpect(jsonPath("$.data[1].tools[0].durationMs").isNumber())
                .andExpect(jsonPath("$.data[1].tools[0].startedAt").isString())
                .andExpect(jsonPath("$.data[1].reasoning.summary").value(containsString("调用工具")))
                .andExpect(jsonPath("$.data[1].reasoning.toolCount").value(1));
    }

}
