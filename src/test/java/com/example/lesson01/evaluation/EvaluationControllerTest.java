package com.example.lesson01.evaluation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItems;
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

    @Test
    void shouldPersistCompleteToolCallingTimeline() throws Exception {
        String taskId = "task-evaluation-0001";
        MvcResult result = mockMvc.perform(post("/api/assistant/messages")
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
                .listRuns(taskId, null)
                .stream()
                .findFirst()
                .orElseThrow();

        mockMvc.perform(get("/api/evaluations/runs").param("query", taskId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].taskId").value(taskId))
                .andExpect(jsonPath("$.data[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.data[0].eventCount", greaterThan(5)));

        mockMvc.perform(get("/api/evaluations/runs/{runId}", run.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.responseText", containsString("召唤师峡谷")))
                .andExpect(jsonPath("$.data.events[*].eventType", hasItems(
                        "TURN_STARTED",
                        "MODEL_REQUEST",
                        "MODEL_RESPONSE_CHUNK",
                        "TOOL_STARTED",
                        "TOOL_COMPLETED",
                        "TURN_COMPLETED"
                )))
                .andExpect(jsonPath("$.data.events[*].payloadJson", hasItems(
                        containsString("get_league_of_legends_overview")
                )));
    }
}
