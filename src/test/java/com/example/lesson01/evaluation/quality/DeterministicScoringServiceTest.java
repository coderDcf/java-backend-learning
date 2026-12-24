package com.example.lesson01.evaluation.quality;

import com.example.lesson01.evaluation.quality.QualityEvaluationModels.CaseRunTask;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ExecutionResult;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.MetricDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.RuleConfiguration;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DeterministicScoringServiceTest {
    private final DeterministicScoringService scoringService = new DeterministicScoringService(
            new ObjectMapper()
    );

    @Test
    void shouldScoreStructuredRuntimeSignals() {
        CaseRunTask testCase = testCase(List.of("Spring", "dependency injection"), 80);
        ExecutionResult result = new ExecutionResult(
                "session",
                "task",
                1L,
                "{\"message\":\"Spring uses dependency injection\"}",
                800,
                120,
                2,
                List.of("lookup_document")
        );
        List<MetricDetails> metrics = List.of(
                metric(1, "事实", "REFERENCE_FACTS", config(List.of(), null, null), true),
                metric(2, "格式", "REGEX", config(List.of(), "\\{.*message.*}", null), true),
                metric(3, "耗时", "MAX_DURATION_MS", config(List.of(), null, 1000L), true),
                metric(4, "Token", "MAX_TOTAL_TOKENS", config(List.of(), null, 200L), true),
                metric(5, "工具", "REQUIRED_TOOL", config(List.of("lookup_document"), null, null), true),
                metric(6, "引用", "MIN_CITATIONS", config(List.of(), null, 2L), true),
                metric(7, "JSON", "JSON_VALID", config(List.of(), null, null), true)
        );

        DeterministicScoringService.ScoreSummary summary = scoringService.score(testCase, metrics, result);

        assertThat(summary.passed()).isTrue();
        assertThat(summary.averageScore()).isEqualByComparingTo(BigDecimal.valueOf(100));
        assertThat(summary.scores()).allMatch(DeterministicScoringService.RuleScore::passed);
    }

    @Test
    void shouldFailWhenARequiredRuleFailsEvenIfWeightedScoreReachesThreshold() {
        CaseRunTask testCase = testCase(List.of(), 40);
        ExecutionResult result = new ExecutionResult(
                "session",
                "task",
                1L,
                "answer contains forbidden phrase",
                20,
                null,
                0,
                List.of()
        );
        List<MetricDetails> metrics = List.of(
                new MetricDetails(
                        1,
                        "关键内容",
                        "CONTAINS_ALL",
                        config(List.of("answer"), null, null),
                        10,
                        false,
                        0
                ),
                metric(2, "禁止内容", "NOT_CONTAINS", config(List.of("forbidden"), null, null), true)
        );

        DeterministicScoringService.ScoreSummary summary = scoringService.score(testCase, metrics, result);

        assertThat(summary.averageScore()).isGreaterThan(BigDecimal.valueOf(40));
        assertThat(summary.passed()).isFalse();
        assertThat(summary.scores()).filteredOn(score -> !score.passed()).hasSize(1);
    }

    private CaseRunTask testCase(List<String> facts, int passingScore) {
        return new CaseRunTask(
                1L,
                2L,
                3L,
                "case",
                "question",
                "expected",
                facts,
                "NORMAL",
                1L,
                passingScore
        );
    }

    private MetricDetails metric(
            long id,
            String name,
            String type,
            RuleConfiguration configuration,
            boolean required
    ) {
        return new MetricDetails(id, name, type, configuration, 1, required, (int) id - 1);
    }

    private RuleConfiguration config(List<String> values, String pattern, Long threshold) {
        return new RuleConfiguration(values, pattern, threshold, false);
    }
}
