package com.example.lesson01.evaluation.quality;

import com.example.lesson01.agent.history.ChatHistoryService;
import com.example.lesson01.evaluation.EvaluationTraceService;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.CreateExperimentRequest;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ExperimentDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ExperimentSummary;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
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

    @Autowired
    private QualityEvaluationRepository repository;

    @Autowired
    private EvaluationTraceService evaluationTraceService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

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

    @Test
    void shouldRejectInvalidRuleConfiguration() throws Exception {
        mockMvc.perform(post("/api/quality-evaluations/datasets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "非法规则测试集",
                                  "description": "验证规则校验",
                                  "passingScore": 80,
                                  "cases": [{
                                    "name": "基础用例",
                                    "userInput": "测试",
                                    "referenceFacts": [],
                                    "priority": "NORMAL"
                                  }],
                                  "metrics": [{
                                    "name": "错误正则",
                                    "type": "REGEX",
                                    "configuration": {"pattern": "["},
                                    "weight": 1,
                                    "required": true
                                  }]
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("评分规则 错误正则 的正则表达式无效"));
    }

    @Test
    void shouldFailCaseWhenRequiredRuleDoesNotMatch() throws Exception {
        long versionId = createDatasetVersionId("失败规则测试集", "永远不会出现的文本");
        ExperimentSummary experiment = service.createExperiment(new CreateExperimentRequest(
                versionId,
                1L,
                "必过规则失败"
        ));

        runner.run(experiment.id());

        ExperimentDetails details = service.getExperiment(1L, experiment.id());
        assertThat(details.summary().status()).isEqualTo("COMPLETED");
        assertThat(details.summary().passedCases()).isZero();
        assertThat(details.caseRuns()).singleElement().satisfies(caseRun -> {
            assertThat(caseRun.passed()).isFalse();
            assertThat(caseRun.score()).isLessThan(java.math.BigDecimal.valueOf(80));
            assertThat(caseRun.scores()).filteredOn(score -> !score.passed()).hasSize(1);
        });
    }

    @Test
    void shouldRecoverInterruptedExperimentAndUseSubmittedAgentSnapshot() throws Exception {
        long versionId = createDatasetVersionId("恢复测试集", "本地对话链路已经接通。");
        String originalModel = jdbcTemplate.queryForObject(
                "SELECT model_name FROM agent_config WHERE id = 1",
                String.class
        );
        ExperimentSummary experiment = service.createExperiment(new CreateExperimentRequest(
                versionId,
                1L,
                "中断恢复"
        ));
        assertThat(repository.claimExperiment(experiment.id())).isTrue();
        QualityEvaluationModels.CaseRunTask caseRun = repository
                .listPendingCaseRuns(experiment.id())
                .getFirst();
        assertThat(repository.claimCaseRun(caseRun.id(), "interrupted-session", "interrupted-task")).isTrue();

        jdbcTemplate.update("UPDATE agent_config SET model_name = ? WHERE id = 1", "changed-after-submit");
        try {
            assertThat(repository.requeueInterruptedExperiments()).isEqualTo(1);
            runner.run(experiment.id());

            ExperimentDetails details = service.getExperiment(1L, experiment.id());
            assertThat(details.summary().status()).isEqualTo("COMPLETED");
            Long traceRunId = details.caseRuns().getFirst().traceRunId();
            assertThat(traceRunId).isNotNull();
            assertThat(evaluationTraceService.getRun(1L, traceRunId).model()).isEqualTo(originalModel);
        }
        finally {
            jdbcTemplate.update("UPDATE agent_config SET model_name = ? WHERE id = 1", originalModel);
        }
    }

    private long createDatasetVersionId(String name, String requiredText) throws Exception {
        String response = mockMvc.perform(post("/api/quality-evaluations/datasets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(datasetJson(name, requiredText)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("version").path("id").asLong();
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
