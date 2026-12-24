package com.example.lesson01.evaluation.quality;

import com.example.lesson01.agent.runtime.AgentRuntimeConfig;
import com.example.lesson01.agent.runtime.AgentRuntimeService;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.CaseInput;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.CreateExperimentRequest;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.DatasetDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.DatasetSummary;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.DatasetVersionDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ExperimentDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ExperimentSummary;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.MetricInput;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.RuleConfiguration;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.SaveDatasetRequest;
import com.example.lesson01.web.ApiNotFoundException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@Service
public class QualityEvaluationService {
    private final QualityEvaluationRepository repository;
    private final AgentRuntimeService agentRuntimeService;
    private final ObjectMapper objectMapper;

    public QualityEvaluationService(
            QualityEvaluationRepository repository,
            AgentRuntimeService agentRuntimeService,
            ObjectMapper objectMapper
    ) {
        this.repository = repository;
        this.agentRuntimeService = agentRuntimeService;
        this.objectMapper = objectMapper;
    }

    public List<DatasetSummary> listDatasets() {
        return repository.listDatasets();
    }

    public DatasetDetails getDataset(long datasetId) {
        return repository.findDataset(datasetId)
                .orElseThrow(() -> new ApiNotFoundException("测试集不存在: " + datasetId));
    }

    @Transactional
    public DatasetDetails createDataset(SaveDatasetRequest request) {
        validateDataset(request);
        long datasetId = repository.insertDataset(
                request.name().strip(),
                normalizeNullable(request.description())
        );
        createVersion(datasetId, request);
        return getDataset(datasetId);
    }

    @Transactional
    public DatasetDetails createDatasetVersion(long datasetId, SaveDatasetRequest request) {
        getDataset(datasetId);
        validateDataset(request);
        repository.updateDataset(
                datasetId,
                request.name().strip(),
                normalizeNullable(request.description())
        );
        createVersion(datasetId, request);
        return getDataset(datasetId);
    }

    @Transactional
    public ExperimentSummary createExperiment(CreateExperimentRequest request) {
        DatasetVersionDetails version = repository.findVersion(request.datasetVersionId())
                .orElseThrow(() -> new ApiNotFoundException(
                        "测试集版本不存在: " + request.datasetVersionId()
                ));
        AgentRuntimeConfig agent = agentRuntimeService.requireActive(request.agentId());
        long experimentId = repository.insertExperiment(
                request.datasetVersionId(),
                request.agentId(),
                request.name().strip(),
                toJson(agent),
                version.cases().size()
        );
        return getExperimentSummary(experimentId);
    }

    public List<ExperimentSummary> listExperiments(long agentId) {
        agentRuntimeService.get(agentId);
        return repository.listExperiments(agentId);
    }

    public ExperimentDetails getExperiment(long agentId, long experimentId) {
        agentRuntimeService.get(agentId);
        ExperimentDetails details = repository.findExperimentDetails(experimentId)
                .orElseThrow(() -> new ApiNotFoundException("评测批次不存在: " + experimentId));
        if (details.summary().agentId() != agentId) {
            throw new ApiNotFoundException("评测批次不存在: " + experimentId);
        }
        return details;
    }

    ExperimentSummary getExperimentSummary(long experimentId) {
        return repository.findExperiment(experimentId)
                .orElseThrow(() -> new ApiNotFoundException("评测批次不存在: " + experimentId));
    }

    private void createVersion(long datasetId, SaveDatasetRequest request) {
        int version = repository.nextVersion(datasetId);
        long versionId = repository.insertVersion(datasetId, version, request.passingScore());
        repository.insertCases(versionId, request.cases());
        repository.insertMetrics(versionId, request.metrics());
    }

    private void validateDataset(SaveDatasetRequest request) {
        List<String> types = request.metrics().stream()
                .map(metric -> metric.type().strip().toUpperCase())
                .toList();
        List<String> unsupported = types.stream()
                .filter(type -> !DeterministicScoringService.SUPPORTED_TYPES.contains(type))
                .distinct()
                .toList();
        if (!unsupported.isEmpty()) {
            throw new IllegalArgumentException("不支持的评分规则: " + unsupported);
        }
        for (MetricInput metric : request.metrics()) {
            validateMetric(metric);
        }
        if (types.contains("EXPECTED_ANSWER")) {
            List<String> missing = request.cases().stream()
                    .filter(testCase -> testCase.expectedAnswer() == null || testCase.expectedAnswer().isBlank())
                    .map(CaseInput::name)
                    .toList();
            if (!missing.isEmpty()) {
                throw new IllegalArgumentException("以下用例缺少期望答案: " + missing);
            }
        }
        if (types.contains("REFERENCE_FACTS")) {
            List<String> missing = request.cases().stream()
                    .filter(testCase -> testCase.referenceFacts() == null || testCase.referenceFacts().isEmpty())
                    .map(CaseInput::name)
                    .toList();
            if (!missing.isEmpty()) {
                throw new IllegalArgumentException("以下用例缺少参考事实: " + missing);
            }
        }
    }

    private void validateMetric(MetricInput metric) {
        String type = metric.type().strip().toUpperCase();
        RuleConfiguration config = metric.configuration();
        List<String> values = config == null || config.values() == null
                ? List.of()
                : config.values().stream().filter(value -> value != null && !value.isBlank()).toList();
        if (List.of("CONTAINS_ALL", "CONTAINS_ANY", "NOT_CONTAINS", "REQUIRED_TOOL", "FORBIDDEN_TOOL")
                .contains(type) && values.isEmpty()) {
            throw new IllegalArgumentException("评分规则 " + metric.name() + " 缺少匹配内容");
        }
        if ("REGEX".equals(type)) {
            if (config == null || config.pattern() == null || config.pattern().isBlank()) {
                throw new IllegalArgumentException("评分规则 " + metric.name() + " 缺少正则表达式");
            }
            try {
                Pattern.compile(config.pattern());
            }
            catch (PatternSyntaxException error) {
                throw new IllegalArgumentException("评分规则 " + metric.name() + " 的正则表达式无效");
            }
        }
        if (List.of("MAX_DURATION_MS", "MAX_TOTAL_TOKENS", "MIN_CITATIONS").contains(type)
                && (config == null || config.threshold() == null || config.threshold() < 0)) {
            throw new IllegalArgumentException("评分规则 " + metric.name() + " 缺少有效阈值");
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        }
        catch (JsonProcessingException error) {
            throw new IllegalStateException("Agent 版本快照创建失败", error);
        }
    }

    private String normalizeNullable(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
