package com.example.lesson01.evaluation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItems;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class EvaluationControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EvaluationTraceService evaluationTraceService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldCompactLegacyChunkPayloadAndLimitRunList() throws Exception {
        String taskId = "task-evaluation-legacy-chunk-0001";
        EvaluationTraceContext trace = evaluationTraceService.start(
                1L,
                "session-evaluation-legacy-chunk-0001",
                taskId,
                "qwen",
                "qwen3.7-plus",
                "验证历史分块压缩"
        );
        evaluationTraceService.record(
                trace,
                "MODEL_RESPONSE_CHUNK",
                "model",
                "历史模型响应块",
                java.util.Map.of("chatResponse", "raw-chunk-payload")
        );
        evaluationTraceService.complete(trace, "完成", null);

        EvaluationModels.RunSummary run = evaluationTraceService
                .listRuns(1L, taskId, null)
                .getFirst();
        String chunkPayload = evaluationTraceService
                .getRun(1L, run.id())
                .events()
                .stream()
                .filter(event -> "MODEL_RESPONSE_CHUNK".equals(event.eventType()))
                .findFirst()
                .orElseThrow()
                .payloadJson();

        assertThat(chunkPayload)
                .contains("\"compacted\":true")
                .doesNotContain("raw-chunk-payload");

        mockMvc.perform(get("/api/evaluations/runs")
                        .param("agentId", "1")
                        .param("pageSize", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(1));
    }

    @Test
    void shouldPersistCancelledRunWithPartialResponse() throws Exception {
        String taskId = "task-evaluation-cancel-0001";
        EvaluationTraceContext trace = evaluationTraceService.start(
                1L,
                "session-evaluation-cancel-0001",
                taskId,
                "qwen",
                "qwen3.7-plus",
                "生成一个较长的回答"
        );

        evaluationTraceService.cancel(trace, "已经生成的部分回答", null);

        mockMvc.perform(get("/api/evaluations/runs")
                        .param("agentId", "1")
                        .param("query", taskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].status").value("CANCELLED"));

        EvaluationModels.RunSummary run = evaluationTraceService
                .listRuns(1L, taskId, "CANCELLED")
                .getFirst();
        mockMvc.perform(get("/api/evaluations/runs")
                        .param("agentId", "1")
                        .param("runId", String.valueOf(run.id())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.responseText").value("已经生成的部分回答"))
                .andExpect(jsonPath("$.data.events[*].eventType", hasItems(
                        "TURN_STARTED",
                        "TURN_CANCELLED"
                )));
    }

    @Test
    void shouldPersistCompleteToolCallingTimeline() throws Exception {
        String taskId = "task-evaluation-0001";
        MvcResult result = mockMvc.perform(post("/api/agents/messages").param("agentId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_EVENT_STREAM, MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sessionId": "session-evaluation-0001",
                                  "taskId": "task-evaluation-0001",
                                  "message": "英雄联盟怎么玩，获胜条件是什么？"
                                }
                                """))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("message.completed")));

        EvaluationModels.RunSummary run = evaluationTraceService
                .listRuns(1L, taskId, null)
                .stream()
                .findFirst()
                .orElseThrow();

        mockMvc.perform(get("/api/evaluations/runs")
                        .param("agentId", "1")
                        .param("query", taskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].agentId").value(1))
                .andExpect(jsonPath("$.data.items[0].taskId").value(taskId))
                .andExpect(jsonPath("$.data.items[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.items[0].eventCount", greaterThan(5)));

        mockMvc.perform(get("/api/evaluations/runs")
                        .param("agentId", "1")
                        .param("runId", String.valueOf(run.id())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.responseText", containsString("召唤师峡谷")))
                .andExpect(jsonPath("$.data.events[*].eventType", hasItems(
                        "TURN_STARTED",
                        "MODEL_REQUEST",
                        "MODEL_RESPONSE_STARTED",
                        "MODEL_RESPONSE_COMPLETED",
                        "TOOL_STARTED",
                        "TOOL_COMPLETED",
                        "TURN_COMPLETED"
                )))
                .andExpect(jsonPath("$.data.events[*].payloadJson", hasItems(
                        containsString("get_league_of_legends_overview")
                )));

        long secondAgentId = insertAgent();
        String isolatedTaskId = "task-evaluation-agent-0002";
        EvaluationTraceContext isolatedTrace = evaluationTraceService.start(
                secondAgentId,
                "session-evaluation-agent-0002",
                isolatedTaskId,
                "stub",
                "qwen3.7-max",
                "验证评测 Agent 隔离"
        );
        evaluationTraceService.complete(isolatedTrace, "隔离评测回答", null);
        EvaluationModels.RunSummary isolatedRun = evaluationTraceService
                .listRuns(secondAgentId, isolatedTaskId, null)
                .getFirst();

        mockMvc.perform(get("/api/evaluations/runs")
                        .param("agentId", "1")
                        .param("query", isolatedTaskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0));

        mockMvc.perform(get("/api/evaluations/runs")
                        .param("agentId", "1")
                        .param("runId", String.valueOf(isolatedRun.id())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("运行追踪不存在")));

        mockMvc.perform(get("/api/evaluations/runs")
                        .param("agentId", String.valueOf(secondAgentId))
                        .param("runId", String.valueOf(isolatedRun.id())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.agentId").value(secondAgentId))
                .andExpect(jsonPath("$.data.taskId").value(isolatedTaskId));
    }

    @Test
    void shouldPageTraceRunsTwentyAtATime() throws Exception {
        String queryToken = "trace-page-" + System.nanoTime();
        for (int index = 0; index < 21; index++) {
            EvaluationTraceContext trace = evaluationTraceService.start(
                    1L,
                    "session-" + queryToken + "-" + index,
                    "task-" + queryToken + "-" + index,
                    "stub",
                    "stub",
                    queryToken + " question " + index
            );
            evaluationTraceService.complete(trace, "answer " + index, null);
        }

        mockMvc.perform(get("/api/evaluations/runs")
                        .param("agentId", "1")
                        .param("query", queryToken)
                        .param("page", "1")
                        .param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(20))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(20))
                .andExpect(jsonPath("$.data.hasMore").value(true));

        mockMvc.perform(get("/api/evaluations/runs")
                        .param("agentId", "1")
                        .param("query", queryToken)
                        .param("page", "2")
                        .param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.hasMore").value(false));
    }

    private long insertAgent() {
        jdbcTemplate.update(
                """
                INSERT INTO agent_config (slug, name, system_prompt, model_name, active)
                VALUES (?, ?, ?, ?, TRUE)
                """,
                "evaluation-isolation-agent",
                "评测隔离助手",
                "你是评测隔离测试助手。",
                "qwen3.7-max"
        );
        return jdbcTemplate.queryForObject(
                "SELECT id FROM agent_config WHERE slug = ?",
                Long.class,
                "evaluation-isolation-agent"
        );
    }
}
