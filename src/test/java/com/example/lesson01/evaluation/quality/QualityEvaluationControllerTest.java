package com.example.lesson01.evaluation.quality;

import com.example.lesson01.agent.history.ChatHistoryService;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.CreateExperimentRequest;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ExperimentSummary;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.quality-evaluation.poll-interval-ms=600000")
@AutoConfigureMockMvc
class QualityEvaluationControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private QualityEvaluationService service;

    @Autowired
    private QualityEvaluationRunner runner;

    @Autowired
    private ChatHistoryService chatHistoryService;

    @Test
    void shouldVersionDatasetExecuteRulesAndKeepEvaluationSessionsOutOfChatHistory() throws Exception {
        int conversationCount = chatHistoryService.listConversations(1L, 1L).size();
        String response = mockMvc.perform(post("/api/quality-evaluations/datasets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(datasetJson("回归测试集", "本地对话链路已经接通。")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version.version").value(1))
                .andExpect(jsonPath("$.data.version.cases.length()").value(1))
                .andExpect(jsonPath("$.data.version.metrics.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        JsonNode dataset = objectMapper.readTree(response).path("data");
        long datasetId = dataset.path("id").asLong();
        long versionId = dataset.path("version").path("id").asLong();

        mockMvc.perform(put("/api/quality-evaluations/datasets")
                        .param("datasetId", String.valueOf(datasetId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(datasetJson("回归测试集 v2", "本地对话链路已经接通。")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version.version").value(2));

        ExperimentSummary experiment = service.createExperiment(new CreateExperimentRequest(
                versionId,
                1L,
                "Stub 确定性回归"
        ));
        runner.run(experiment.id());

        mockMvc.perform(get("/api/quality-evaluations/experiments")
                        .param("agentId", "1")
                        .param("experimentId", String.valueOf(experiment.id())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.summary.completedCases").value(1))
                .andExpect(jsonPath("$.data.summary.passedCases").value(1))
                .andExpect(jsonPath("$.data.summary.averageScore").value(100.0))
                .andExpect(jsonPath("$.data.caseRuns[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.caseRuns[0].passed").value(true))
                .andExpect(jsonPath("$.data.caseRuns[0].traceRunId").isNumber())
                .andExpect(jsonPath("$.data.caseRuns[0].scores.length()").value(2));

        assertThat(chatHistoryService.listConversations(1L, 1L)).hasSize(conversationCount);
    }

    private String datasetJson(String name, String requiredText) {
        return """
                {
                  "name": "%s",
                  "description": "验证确定性评分闭环",
                  "passingScore": 80,
                  "cases": [
                    {
                      "name": "基础回答",
                      "userInput": "请回答一个回归测试问题",
                      "expectedAnswer": "本地对话链路已经接通。",
                      "referenceFacts": ["本地对话链路"],
                      "priority": "HIGH"
                    }
                  ],
                  "metrics": [
                    {
                      "name": "关键内容",
                      "type": "CONTAINS_ALL",
                      "configuration": {
                        "values": ["%s"],
                        "caseSensitive": false
                      },
                      "weight": 2,
                      "required": true
                    },
                    {
                      "name": "禁止错误文案",
                      "type": "NOT_CONTAINS",
                      "configuration": {
                        "values": ["服务器内部错误"],
                        "caseSensitive": false
                      },
                      "weight": 1,
                      "required": true
                    }
                  ]
                }
                """.formatted(name, requiredText);
    }
}
