package com.example.lesson01.evaluation.quality;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class QualityEvaluationModels {
    private QualityEvaluationModels() {
    }

    public record RuleConfiguration(
            List<String> values,
            String pattern,
            Long threshold,
            Boolean caseSensitive
    ) {
    }

    public record SaveDatasetRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 1000) String description,
            @NotNull @Min(0) @Max(100) Integer passingScore,
            @NotNull @Size(min = 1, max = 200) List<@Valid CaseInput> cases,
            @NotNull @Size(min = 1, max = 50) List<@Valid MetricInput> metrics
    ) {
    }

    public record CaseInput(
            @NotBlank @Size(max = 200) String name,
            @NotBlank @Size(max = 20000) String userInput,
            @Size(max = 20000) String expectedAnswer,
            @Size(max = 50) List<@NotBlank @Size(max = 1000) String> referenceFacts,
            @NotBlank @Pattern(regexp = "LOW|NORMAL|HIGH|CRITICAL") String priority
    ) {
    }

    public record MetricInput(
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 40) String type,
            @Valid RuleConfiguration configuration,
            @NotNull @Min(1) @Max(100) Integer weight,
            @NotNull Boolean required
    ) {
    }

    public record CreateExperimentRequest(
            @NotNull Long datasetVersionId,
            @NotNull Long agentId,
            @NotBlank @Size(max = 200) String name
    ) {
    }

    public record DatasetSummary(
            long id,
            String name,
            String description,
            long latestVersionId,
            int latestVersion,
            int passingScore,
            int caseCount,
            int metricCount,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
    }

    public record DatasetDetails(
            long id,
            String name,
            String description,
            DatasetVersionDetails version,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
    }

    public record DatasetVersionDetails(
            long id,
            int version,
            int passingScore,
            List<CaseDetails> cases,
            List<MetricDetails> metrics,
            LocalDateTime createdAt
    ) {
    }

    public record CaseDetails(
            long id,
            String name,
            String userInput,
            String expectedAnswer,
            List<String> referenceFacts,
            String priority,
            int sortOrder
    ) {
    }

    public record MetricDetails(
            long id,
            String name,
            String type,
            RuleConfiguration configuration,
            int weight,
            boolean required,
            int sortOrder
    ) {
    }

    public record ExperimentSummary(
            long id,
            long datasetVersionId,
            long datasetId,
            String datasetName,
            int datasetVersion,
            long agentId,
            String agentName,
            String name,
            String status,
            int totalCases,
            int completedCases,
            int passedCases,
            BigDecimal averageScore,
            String errorMessage,
            LocalDateTime createdAt,
            LocalDateTime startedAt,
            LocalDateTime completedAt
    ) {
    }

    public record ExperimentDetails(
            ExperimentSummary summary,
            List<CaseRunDetails> caseRuns
    ) {
    }

    public record CaseRunDetails(
            long id,
            long caseId,
            String caseName,
            String userInput,
            String expectedAnswer,
            String priority,
            String status,
            String responseText,
            String errorMessage,
            Long durationMs,
            Integer totalTokens,
            int citationCount,
            List<String> toolNames,
            BigDecimal score,
            Boolean passed,
            Long traceRunId,
            LocalDateTime startedAt,
            LocalDateTime completedAt,
            List<ScoreDetails> scores
    ) {
    }

    public record ScoreDetails(
            long id,
            long metricId,
            String metricName,
            String metricType,
            BigDecimal score,
            boolean passed,
            String reason
    ) {
    }

    record CaseRunTask(
            long id,
            long experimentId,
            long caseId,
            String caseName,
            String userInput,
            String expectedAnswer,
            List<String> referenceFacts,
            String priority,
            long agentId,
            int passingScore
    ) {
    }

    record ExecutionResult(
            String sessionId,
            String taskId,
            Long traceRunId,
            String responseText,
            long durationMs,
            Integer totalTokens,
            int citationCount,
            List<String> toolNames
    ) {
    }
}
