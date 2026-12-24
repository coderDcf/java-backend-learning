package com.example.lesson01.evaluation.quality;

import com.example.lesson01.agent.AssistantReplyEvent;
import com.example.lesson01.agent.AssistantService;
import com.example.lesson01.agent.TokenUsageDetails;
import com.example.lesson01.agent.history.ChatHistoryService;
import com.example.lesson01.agent.history.ChatPromptMessage;
import com.example.lesson01.agent.runtime.AgentRuntimeConfig;
import com.example.lesson01.agent.skill.SkillInvocationService;
import com.example.lesson01.evaluation.EvaluationTraceContext;
import com.example.lesson01.evaluation.EvaluationTraceService;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.CaseRunTask;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.DatasetVersionDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ExecutionResult;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ExperimentSummary;
import com.example.lesson01.knowledge.KnowledgeSearchResult;
import com.example.lesson01.knowledge.KnowledgeService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class QualityEvaluationRunner {
    private static final Logger LOGGER = LoggerFactory.getLogger(QualityEvaluationRunner.class);

    private final QualityEvaluationRepository repository;
    private final DeterministicScoringService scoringService;
    private final AssistantService assistantService;
    private final ChatHistoryService chatHistoryService;
    private final EvaluationTraceService traceService;
    private final KnowledgeService knowledgeService;
    private final SkillInvocationService skillInvocationService;
    private final ObjectMapper objectMapper;

    public QualityEvaluationRunner(
            QualityEvaluationRepository repository,
            DeterministicScoringService scoringService,
            AssistantService assistantService,
            ChatHistoryService chatHistoryService,
            EvaluationTraceService traceService,
            KnowledgeService knowledgeService,
            SkillInvocationService skillInvocationService,
            ObjectMapper objectMapper
    ) {
        this.repository = repository;
        this.scoringService = scoringService;
        this.assistantService = assistantService;
        this.chatHistoryService = chatHistoryService;
        this.traceService = traceService;
        this.knowledgeService = knowledgeService;
        this.skillInvocationService = skillInvocationService;
        this.objectMapper = objectMapper;
    }

    public void run(long experimentId) {
        if (!repository.claimExperiment(experimentId)) {
            return;
        }
        try {
            ExperimentSummary experiment = repository.findExperiment(experimentId).orElseThrow();
            DatasetVersionDetails version = repository.findVersion(experiment.datasetVersionId()).orElseThrow();
            AgentRuntimeConfig agent = readAgentSnapshot(experimentId);
            for (CaseRunTask task : repository.listPendingCaseRuns(experimentId)) {
                executeCase(agent, version, task);
                repository.refreshExperimentProgress(experimentId);
            }
            repository.completeExperiment(experimentId);
        }
        catch (RuntimeException error) {
            LOGGER.error("质量评测批次执行失败: experimentId={}", experimentId, error);
            repository.failExperiment(experimentId, readableMessage(error));
        }
    }

    private void executeCase(
            AgentRuntimeConfig agent,
            DatasetVersionDetails version,
            CaseRunTask testCase
    ) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String sessionId = "eval-" + testCase.experimentId() + "-" + testCase.caseId() + "-" + suffix;
        String taskId = "eval-task-" + testCase.id() + "-" + suffix;
        if (!repository.claimCaseRun(testCase.id(), sessionId, taskId)) {
            return;
        }
        EvaluationTraceContext trace = null;
        try {
            long startedAt = System.nanoTime();
            chatHistoryService.startEvaluationTurn(agent.id(), sessionId, taskId, testCase.userInput());
            List<ChatPromptMessage> prompt = chatHistoryService.getEvaluationPromptMessages(agent.id(), sessionId);
            trace = traceService.start(
                    agent.id(),
                    sessionId,
                    taskId,
                    assistantService.provider(),
                    agent.modelName(),
                    testCase.userInput()
            );
            StringBuilder response = new StringBuilder();
            AtomicReference<TokenUsageDetails> usage = new AtomicReference<>();
            List<KnowledgeSearchResult> citations = new ArrayList<>();
            Set<String> toolNames = new LinkedHashSet<>();
            assistantService.streamReply(agent, sessionId, taskId, prompt, trace)
                    .doOnNext(event -> collect(event, response, usage, citations, toolNames))
                    .timeout(Duration.ofMinutes(3))
                    .blockLast();

            long messageId = chatHistoryService.saveEvaluationAssistantMessage(
                    agent.id(),
                    sessionId,
                    taskId,
                    response.toString(),
                    usage.get()
            );
            knowledgeService.saveCitations(messageId, citations);
            traceService.complete(trace, response.toString(), usage.get());
            skillInvocationService.complete(agent.id(), taskId);
            ExecutionResult result = new ExecutionResult(
                    sessionId,
                    taskId,
                    traceService.findRunId(taskId),
                    response.toString(),
                    Duration.ofNanos(System.nanoTime() - startedAt).toMillis(),
                    usage.get() == null ? null : usage.get().totalTokens(),
                    citations.size(),
                    List.copyOf(toolNames)
            );
            DeterministicScoringService.ScoreSummary scores = scoringService.score(
                    testCase,
                    version.metrics(),
                    result
            );
            repository.replaceScores(testCase.id(), scores.scores());
            repository.completeCaseRun(
                    testCase.id(),
                    result.responseText(),
                    result.durationMs(),
                    result.totalTokens(),
                    result.citationCount(),
                    result.toolNames(),
                    scores.averageScore(),
                    scores.passed(),
                    result.traceRunId()
            );
        }
        catch (RuntimeException error) {
            LOGGER.warn(
                    "质量评测用例执行失败: experimentId={}, caseId={}",
                    testCase.experimentId(),
                    testCase.caseId(),
                    error
            );
            if (trace != null) {
                try {
                    traceService.fail(trace, error);
                }
                catch (RuntimeException traceError) {
                    LOGGER.warn("质量评测运行追踪保存失败: taskId={}", taskId, traceError);
                }
            }
            try {
                skillInvocationService.fail(agent.id(), taskId, error);
            }
            catch (RuntimeException auditError) {
                LOGGER.warn("质量评测 Skill 审计保存失败: taskId={}", taskId, auditError);
            }
            repository.failCaseRun(testCase.id(), readableMessage(error), traceService.findRunId(taskId));
        }
    }

    private void collect(
            AssistantReplyEvent event,
            StringBuilder response,
            AtomicReference<TokenUsageDetails> usage,
            List<KnowledgeSearchResult> citations,
            Set<String> toolNames
    ) {
        if ("message.delta".equals(event.type())) {
            response.append(event.content());
        }
        if ("message.usage".equals(event.type())) {
            usage.set(event.usage());
        }
        if (event.citation() != null) {
            citations.add(event.citation());
        }
        if (event.tool() != null) {
            toolNames.add(event.tool().name());
        }
    }

    private String readableMessage(Throwable error) {
        if (error.getMessage() != null && !error.getMessage().isBlank()) {
            return error.getMessage();
        }
        return error.getClass().getSimpleName();
    }

    private AgentRuntimeConfig readAgentSnapshot(long experimentId) {
        try {
            return objectMapper.readValue(
                    repository.findAgentSnapshot(experimentId),
                    AgentRuntimeConfig.class
            );
        }
        catch (JsonProcessingException error) {
            throw new IllegalStateException("Agent 版本快照无法读取", error);
        }
    }
}
