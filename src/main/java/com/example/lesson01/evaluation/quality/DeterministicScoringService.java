package com.example.lesson01.evaluation.quality;

import com.example.lesson01.evaluation.quality.QualityEvaluationModels.CaseRunTask;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ExecutionResult;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.MetricDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.RuleConfiguration;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
class DeterministicScoringService {
    static final Set<String> SUPPORTED_TYPES = Set.of(
            "EXPECTED_ANSWER",
            "REFERENCE_FACTS",
            "CONTAINS_ALL",
            "CONTAINS_ANY",
            "NOT_CONTAINS",
            "REGEX",
            "MAX_DURATION_MS",
            "MAX_TOTAL_TOKENS",
            "REQUIRED_TOOL",
            "FORBIDDEN_TOOL",
            "MIN_CITATIONS",
            "JSON_VALID"
    );

    private final ObjectMapper objectMapper;

    DeterministicScoringService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    ScoreSummary score(
            CaseRunTask testCase,
            List<MetricDetails> metrics,
            ExecutionResult result
    ) {
        List<WeightedScore> weightedScores = metrics.stream()
                .map(metric -> new WeightedScore(metric, evaluate(testCase, metric, result)))
                .toList();
        int totalWeight = weightedScores.stream().mapToInt(item -> item.metric().weight()).sum();
        BigDecimal weightedTotal = weightedScores.stream()
                .map(item -> item.score().score().multiply(BigDecimal.valueOf(item.metric().weight())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal average = totalWeight == 0
                ? BigDecimal.ZERO
                : weightedTotal.divide(BigDecimal.valueOf(totalWeight), 2, RoundingMode.HALF_UP);
        boolean requiredPassed = weightedScores.stream()
                .filter(item -> item.metric().required())
                .allMatch(item -> item.score().passed());
        boolean passed = requiredPassed
                && average.compareTo(BigDecimal.valueOf(testCase.passingScore())) >= 0;
        return new ScoreSummary(
                weightedScores.stream().map(WeightedScore::score).toList(),
                average,
                passed
        );
    }

    private RuleScore evaluate(CaseRunTask testCase, MetricDetails metric, ExecutionResult result) {
        RuleConfiguration config = metric.configuration() == null
                ? new RuleConfiguration(List.of(), null, null, false)
                : metric.configuration();
        String response = result.responseText() == null ? "" : result.responseText();
        return switch (metric.type()) {
            case "EXPECTED_ANSWER" -> booleanScore(
                    metric,
                    normalize(response, config).equals(normalize(testCase.expectedAnswer(), config)),
                    "回答与期望答案一致",
                    "回答与期望答案不一致"
            );
            case "REFERENCE_FACTS" -> containsAll(metric, response, testCase.referenceFacts(), config);
            case "CONTAINS_ALL" -> containsAll(metric, response, values(config), config);
            case "CONTAINS_ANY" -> containsAny(metric, response, values(config), config);
            case "NOT_CONTAINS" -> containsNone(metric, response, values(config), config);
            case "REGEX" -> booleanScore(
                    metric,
                    Pattern.compile(config.pattern(), config.caseSensitive() == Boolean.TRUE ? 0 : Pattern.CASE_INSENSITIVE)
                            .matcher(response)
                            .find(),
                    "回答匹配正则表达式",
                    "回答未匹配正则表达式"
            );
            case "MAX_DURATION_MS" -> thresholdScore(
                    metric,
                    result.durationMs(),
                    config.threshold(),
                    "耗时"
            );
            case "MAX_TOTAL_TOKENS" -> result.totalTokens() == null
                    ? booleanScore(metric, false, "", "模型未返回 Token 用量")
                    : thresholdScore(metric, result.totalTokens(), config.threshold(), "Token");
            case "REQUIRED_TOOL" -> containsTool(metric, result.toolNames(), values(config), true);
            case "FORBIDDEN_TOOL" -> containsTool(metric, result.toolNames(), values(config), false);
            case "MIN_CITATIONS" -> booleanScore(
                    metric,
                    result.citationCount() >= config.threshold(),
                    "引用数量满足要求: " + result.citationCount(),
                    "引用数量不足: " + result.citationCount() + " < " + config.threshold()
            );
            case "JSON_VALID" -> jsonScore(metric, response);
            default -> throw new IllegalArgumentException("不支持的评分规则: " + metric.type());
        };
    }

    private RuleScore containsAll(
            MetricDetails metric,
            String response,
            List<String> expected,
            RuleConfiguration config
    ) {
        List<String> missing = expected.stream()
                .filter(value -> !normalize(response, config).contains(normalize(value, config)))
                .toList();
        return booleanScore(
                metric,
                !expected.isEmpty() && missing.isEmpty(),
                "全部要求内容均已命中",
                expected.isEmpty() ? "未配置需要命中的内容" : "缺少内容: " + missing
        );
    }

    private RuleScore containsAny(
            MetricDetails metric,
            String response,
            List<String> expected,
            RuleConfiguration config
    ) {
        boolean matched = expected.stream()
                .anyMatch(value -> normalize(response, config).contains(normalize(value, config)));
        return booleanScore(metric, matched, "命中至少一项要求内容", "未命中任一要求内容");
    }

    private RuleScore containsNone(
            MetricDetails metric,
            String response,
            List<String> forbidden,
            RuleConfiguration config
    ) {
        List<String> matched = forbidden.stream()
                .filter(value -> normalize(response, config).contains(normalize(value, config)))
                .toList();
        return booleanScore(
                metric,
                matched.isEmpty(),
                "未出现禁止内容",
                "出现禁止内容: " + matched
        );
    }

    private RuleScore containsTool(
            MetricDetails metric,
            List<String> actualTools,
            List<String> configuredTools,
            boolean required
    ) {
        boolean found = configuredTools.stream().anyMatch(actualTools::contains);
        boolean passed = required ? found : !found;
        return booleanScore(
                metric,
                passed,
                required ? "已调用指定工具" : "未调用禁止工具",
                required ? "未调用指定工具: " + configuredTools : "调用了禁止工具: " + configuredTools
        );
    }

    private RuleScore thresholdScore(
            MetricDetails metric,
            long actual,
            Long threshold,
            String label
    ) {
        boolean passed = threshold != null && actual <= threshold;
        return booleanScore(
                metric,
                passed,
                label + "未超过阈值: " + actual,
                threshold == null ? label + "阈值未配置" : label + "超过阈值: " + actual + " > " + threshold
        );
    }

    private RuleScore jsonScore(MetricDetails metric, String response) {
        try {
            objectMapper.readTree(response);
            return booleanScore(metric, true, "回答是有效 JSON", "");
        }
        catch (Exception error) {
            return booleanScore(metric, false, "", "回答不是有效 JSON");
        }
    }

    private RuleScore booleanScore(
            MetricDetails metric,
            boolean passed,
            String successReason,
            String failureReason
    ) {
        return new RuleScore(
                metric.id(),
                metric.name(),
                metric.type(),
                passed ? BigDecimal.valueOf(100) : BigDecimal.ZERO,
                passed,
                passed ? successReason : failureReason
        );
    }

    private List<String> values(RuleConfiguration config) {
        return config.values() == null ? List.of() : config.values();
    }

    private String normalize(String value, RuleConfiguration config) {
        String normalized = value == null ? "" : value.strip().replaceAll("\\s+", " ");
        return config.caseSensitive() == Boolean.TRUE
                ? normalized
                : normalized.toLowerCase(Locale.ROOT);
    }

    record RuleScore(
            long metricId,
            String metricName,
            String metricType,
            BigDecimal score,
            boolean passed,
            String reason
    ) {
    }

    record ScoreSummary(List<RuleScore> scores, BigDecimal averageScore, boolean passed) {
    }

    private record WeightedScore(MetricDetails metric, RuleScore score) {
    }
}
