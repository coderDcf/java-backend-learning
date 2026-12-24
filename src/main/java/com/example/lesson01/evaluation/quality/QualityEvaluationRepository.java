package com.example.lesson01.evaluation.quality;

import com.example.lesson01.evaluation.quality.QualityEvaluationModels.CaseDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.CaseInput;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.CaseRunDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.CaseRunTask;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.DatasetDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.DatasetSummary;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.DatasetVersionDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ExperimentDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ExperimentSummary;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.MetricDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.MetricInput;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.RuleConfiguration;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ScoreDetails;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
class QualityEvaluationRepository {
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    QualityEvaluationRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    List<DatasetSummary> listDatasets() {
        return jdbcTemplate.query(
                """
                SELECT dataset.id, dataset.name, dataset.description,
                       version.id AS latest_version_id, version.version_no,
                       version.passing_score,
                       (SELECT COUNT(*) FROM quality_eval_case c
                        WHERE c.dataset_version_id = version.id) AS case_count,
                       (SELECT COUNT(*) FROM quality_eval_metric m
                        WHERE m.dataset_version_id = version.id) AS metric_count,
                       dataset.created_at, dataset.updated_at
                FROM quality_eval_dataset dataset
                JOIN quality_eval_dataset_version version
                  ON version.dataset_id = dataset.id
                 AND version.version_no = (
                     SELECT MAX(v2.version_no)
                     FROM quality_eval_dataset_version v2
                     WHERE v2.dataset_id = dataset.id
                 )
                ORDER BY dataset.updated_at DESC, dataset.id DESC
                """,
                (resultSet, rowNumber) -> new DatasetSummary(
                        resultSet.getLong("id"),
                        resultSet.getString("name"),
                        resultSet.getString("description"),
                        resultSet.getLong("latest_version_id"),
                        resultSet.getInt("version_no"),
                        resultSet.getInt("passing_score"),
                        resultSet.getInt("case_count"),
                        resultSet.getInt("metric_count"),
                        toLocalDateTime(resultSet.getTimestamp("created_at")),
                        toLocalDateTime(resultSet.getTimestamp("updated_at"))
                )
        );
    }

    Optional<DatasetDetails> findDataset(long datasetId) {
        return jdbcTemplate.query(
                """
                SELECT dataset.id, dataset.name, dataset.description,
                       version.id AS version_id, version.version_no,
                       version.passing_score, version.created_at AS version_created_at,
                       dataset.created_at, dataset.updated_at
                FROM quality_eval_dataset dataset
                JOIN quality_eval_dataset_version version
                  ON version.dataset_id = dataset.id
                 AND version.version_no = (
                     SELECT MAX(v2.version_no)
                     FROM quality_eval_dataset_version v2
                     WHERE v2.dataset_id = dataset.id
                 )
                WHERE dataset.id = ?
                """,
                (resultSet, rowNumber) -> {
                    long versionId = resultSet.getLong("version_id");
                    return new DatasetDetails(
                            resultSet.getLong("id"),
                            resultSet.getString("name"),
                            resultSet.getString("description"),
                            new DatasetVersionDetails(
                                    versionId,
                                    resultSet.getInt("version_no"),
                                    resultSet.getInt("passing_score"),
                                    listCases(versionId),
                                    listMetrics(versionId),
                                    toLocalDateTime(resultSet.getTimestamp("version_created_at"))
                            ),
                            toLocalDateTime(resultSet.getTimestamp("created_at")),
                            toLocalDateTime(resultSet.getTimestamp("updated_at"))
                    );
                },
                datasetId
        ).stream().findFirst();
    }

    Optional<DatasetVersionDetails> findVersion(long versionId) {
        return jdbcTemplate.query(
                """
                SELECT id, version_no, passing_score, created_at
                FROM quality_eval_dataset_version
                WHERE id = ?
                """,
                (resultSet, rowNumber) -> new DatasetVersionDetails(
                        resultSet.getLong("id"),
                        resultSet.getInt("version_no"),
                        resultSet.getInt("passing_score"),
                        listCases(versionId),
                        listMetrics(versionId),
                        toLocalDateTime(resultSet.getTimestamp("created_at"))
                ),
                versionId
        ).stream().findFirst();
    }

    long insertDataset(String name, String description) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO quality_eval_dataset (name, description) VALUES (?, ?)",
                    new String[]{"id"}
            );
            statement.setString(1, name);
            statement.setString(2, description);
            return statement;
        }, keys);
        return requiredKey(keys, "测试集");
    }

    void updateDataset(long datasetId, String name, String description) {
        jdbcTemplate.update(
                """
                UPDATE quality_eval_dataset
                SET name = ?, description = ?, updated_at = CURRENT_TIMESTAMP(6)
                WHERE id = ?
                """,
                name,
                description,
                datasetId
        );
    }

    int nextVersion(long datasetId) {
        Integer value = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(version_no), 0) + 1 FROM quality_eval_dataset_version WHERE dataset_id = ?",
                Integer.class,
                datasetId
        );
        return value == null ? 1 : value;
    }

    long insertVersion(long datasetId, int version, int passingScore) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    """
                    INSERT INTO quality_eval_dataset_version (dataset_id, version_no, passing_score)
                    VALUES (?, ?, ?)
                    """,
                    new String[]{"id"}
            );
            statement.setLong(1, datasetId);
            statement.setInt(2, version);
            statement.setInt(3, passingScore);
            return statement;
        }, keys);
        return requiredKey(keys, "测试集版本");
    }

    void insertCases(long versionId, List<CaseInput> cases) {
        for (int index = 0; index < cases.size(); index++) {
            CaseInput input = cases.get(index);
            jdbcTemplate.update(
                    """
                    INSERT INTO quality_eval_case (
                        dataset_version_id, name, user_input, expected_answer,
                        reference_facts_json, priority, sort_order
                    ) VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    versionId,
                    input.name().strip(),
                    input.userInput().strip(),
                    normalizeNullable(input.expectedAnswer()),
                    toJson(input.referenceFacts() == null ? List.of() : input.referenceFacts()),
                    input.priority(),
                    index
            );
        }
    }

    void insertMetrics(long versionId, List<MetricInput> metrics) {
        for (int index = 0; index < metrics.size(); index++) {
            MetricInput input = metrics.get(index);
            RuleConfiguration configuration = input.configuration() == null
                    ? new RuleConfiguration(List.of(), null, null, false)
                    : input.configuration();
            jdbcTemplate.update(
                    """
                    INSERT INTO quality_eval_metric (
                        dataset_version_id, name, metric_type, configuration_json,
                        weight, required_flag, sort_order
                    ) VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    versionId,
                    input.name().strip(),
                    input.type().strip().toUpperCase(),
                    toJson(configuration),
                    input.weight(),
                    input.required(),
                    index
            );
        }
    }

    long insertExperiment(
            long versionId,
            long agentId,
            String name,
            String agentSnapshotJson,
            int totalCases
    ) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    """
                    INSERT INTO quality_eval_experiment (
                        dataset_version_id, agent_id, name, status,
                        total_cases, agent_snapshot_json
                    ) VALUES (?, ?, ?, 'QUEUED', ?, ?)
                    """,
                    new String[]{"id"}
            );
            statement.setLong(1, versionId);
            statement.setLong(2, agentId);
            statement.setString(3, name);
            statement.setInt(4, totalCases);
            statement.setString(5, agentSnapshotJson);
            return statement;
        }, keys);
        long experimentId = requiredKey(keys, "评测批次");
        jdbcTemplate.update(
                """
                INSERT INTO quality_eval_case_run (experiment_id, case_id, status, tool_names_json)
                SELECT ?, id, 'QUEUED', '[]'
                FROM quality_eval_case
                WHERE dataset_version_id = ?
                ORDER BY sort_order
                """,
                experimentId,
                versionId
        );
        return experimentId;
    }

    List<ExperimentSummary> listExperiments(long agentId) {
        return jdbcTemplate.query(
                experimentSummarySql() + " WHERE experiment.agent_id = ? ORDER BY experiment.created_at DESC LIMIT 100",
                this::mapExperimentSummary,
                agentId
        );
    }

    Optional<ExperimentSummary> findExperiment(long experimentId) {
        return jdbcTemplate.query(
                experimentSummarySql() + " WHERE experiment.id = ?",
                this::mapExperimentSummary,
                experimentId
        ).stream().findFirst();
    }

    String findAgentSnapshot(long experimentId) {
        return jdbcTemplate.query(
                "SELECT agent_snapshot_json FROM quality_eval_experiment WHERE id = ?",
                (resultSet, rowNumber) -> resultSet.getString("agent_snapshot_json"),
                experimentId
        ).stream().findFirst().orElseThrow();
    }

    Optional<ExperimentDetails> findExperimentDetails(long experimentId) {
        return findExperiment(experimentId)
                .map(summary -> new ExperimentDetails(summary, listCaseRuns(experimentId)));
    }

    int requeueInterruptedExperiments() {
        jdbcTemplate.update(
                "UPDATE quality_eval_case_run SET status = 'QUEUED' WHERE status = 'RUNNING'"
        );
        return jdbcTemplate.update(
                """
                UPDATE quality_eval_experiment
                SET status = 'QUEUED', error_message = NULL
                WHERE status = 'PROCESSING'
                """
        );
    }

    List<Long> listQueuedExperimentIds(int limit) {
        return jdbcTemplate.query(
                """
                SELECT id FROM quality_eval_experiment
                WHERE status = 'QUEUED'
                ORDER BY created_at, id
                LIMIT ?
                """,
                (resultSet, rowNumber) -> resultSet.getLong("id"),
                limit
        );
    }

    boolean claimExperiment(long experimentId) {
        return jdbcTemplate.update(
                """
                UPDATE quality_eval_experiment
                SET status = 'PROCESSING', started_at = COALESCE(started_at, CURRENT_TIMESTAMP(6)),
                    error_message = NULL
                WHERE id = ? AND status = 'QUEUED'
                """,
                experimentId
        ) == 1;
    }

    List<CaseRunTask> listPendingCaseRuns(long experimentId) {
        return jdbcTemplate.query(
                """
                SELECT run.id, run.experiment_id, c.id AS case_id, c.name AS case_name,
                       c.user_input, c.expected_answer, c.reference_facts_json, c.priority,
                       experiment.agent_id, version.passing_score
                FROM quality_eval_case_run run
                JOIN quality_eval_case c ON c.id = run.case_id
                JOIN quality_eval_experiment experiment ON experiment.id = run.experiment_id
                JOIN quality_eval_dataset_version version ON version.id = experiment.dataset_version_id
                WHERE run.experiment_id = ? AND run.status = 'QUEUED'
                ORDER BY c.sort_order, c.id
                """,
                (resultSet, rowNumber) -> new CaseRunTask(
                        resultSet.getLong("id"),
                        resultSet.getLong("experiment_id"),
                        resultSet.getLong("case_id"),
                        resultSet.getString("case_name"),
                        resultSet.getString("user_input"),
                        resultSet.getString("expected_answer"),
                        fromStringList(resultSet.getString("reference_facts_json")),
                        resultSet.getString("priority"),
                        resultSet.getLong("agent_id"),
                        resultSet.getInt("passing_score")
                ),
                experimentId
        );
    }

    boolean claimCaseRun(long caseRunId, String sessionId, String taskId) {
        return jdbcTemplate.update(
                """
                UPDATE quality_eval_case_run
                SET status = 'RUNNING', session_id = ?, task_id = ?,
                    started_at = CURRENT_TIMESTAMP(6), error_message = NULL
                WHERE id = ? AND status = 'QUEUED'
                """,
                sessionId,
                taskId,
                caseRunId
        ) == 1;
    }

    void completeCaseRun(
            long caseRunId,
            String responseText,
            long durationMs,
            Integer totalTokens,
            int citationCount,
            List<String> toolNames,
            BigDecimal score,
            boolean passed,
            Long traceRunId
    ) {
        jdbcTemplate.update(
                """
                UPDATE quality_eval_case_run
                SET status = 'COMPLETED', response_text = ?, duration_ms = ?, total_tokens = ?,
                    citation_count = ?, tool_names_json = ?, score = ?, passed = ?,
                    trace_run_id = ?, completed_at = CURRENT_TIMESTAMP(6)
                WHERE id = ? AND status = 'RUNNING'
                """,
                responseText,
                durationMs,
                totalTokens,
                citationCount,
                toJson(toolNames),
                score,
                passed,
                traceRunId,
                caseRunId
        );
    }

    void failCaseRun(long caseRunId, String errorMessage, Long traceRunId) {
        jdbcTemplate.update(
                """
                UPDATE quality_eval_case_run
                SET status = 'FAILED', error_message = ?, trace_run_id = ?,
                    passed = FALSE, score = 0, completed_at = CURRENT_TIMESTAMP(6)
                WHERE id = ? AND status = 'RUNNING'
                """,
                limit(errorMessage, 1000),
                traceRunId,
                caseRunId
        );
    }

    void replaceScores(long caseRunId, List<DeterministicScoringService.RuleScore> scores) {
        jdbcTemplate.update("DELETE FROM quality_eval_score WHERE case_run_id = ?", caseRunId);
        for (DeterministicScoringService.RuleScore score : scores) {
            jdbcTemplate.update(
                    """
                    INSERT INTO quality_eval_score (
                        case_run_id, metric_id, metric_name, metric_type, score, passed, reason
                    ) VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    caseRunId,
                    score.metricId(),
                    score.metricName(),
                    score.metricType(),
                    score.score(),
                    score.passed(),
                    limit(score.reason(), 1000)
            );
        }
    }

    void refreshExperimentProgress(long experimentId) {
        jdbcTemplate.update(
                """
                UPDATE quality_eval_experiment
                SET completed_cases = (
                        SELECT COUNT(*) FROM quality_eval_case_run run
                        WHERE run.experiment_id = ? AND run.status IN ('COMPLETED', 'FAILED')
                    ),
                    passed_cases = (
                        SELECT COUNT(*) FROM quality_eval_case_run run
                        WHERE run.experiment_id = ? AND run.passed = TRUE
                    ),
                    average_score = (
                        SELECT AVG(run.score) FROM quality_eval_case_run run
                        WHERE run.experiment_id = ? AND run.score IS NOT NULL
                    )
                WHERE id = ?
                """,
                experimentId,
                experimentId,
                experimentId,
                experimentId
        );
    }

    void completeExperiment(long experimentId) {
        refreshExperimentProgress(experimentId);
        jdbcTemplate.update(
                """
                UPDATE quality_eval_experiment
                SET status = 'COMPLETED', completed_at = CURRENT_TIMESTAMP(6)
                WHERE id = ? AND status = 'PROCESSING'
                """,
                experimentId
        );
    }

    void failExperiment(long experimentId, String errorMessage) {
        refreshExperimentProgress(experimentId);
        jdbcTemplate.update(
                """
                UPDATE quality_eval_experiment
                SET status = 'FAILED', error_message = ?, completed_at = CURRENT_TIMESTAMP(6)
                WHERE id = ? AND status = 'PROCESSING'
                """,
                limit(errorMessage, 1000),
                experimentId
        );
    }

    private List<CaseDetails> listCases(long versionId) {
        return jdbcTemplate.query(
                """
                SELECT id, name, user_input, expected_answer, reference_facts_json, priority, sort_order
                FROM quality_eval_case
                WHERE dataset_version_id = ?
                ORDER BY sort_order, id
                """,
                (resultSet, rowNumber) -> new CaseDetails(
                        resultSet.getLong("id"),
                        resultSet.getString("name"),
                        resultSet.getString("user_input"),
                        resultSet.getString("expected_answer"),
                        fromStringList(resultSet.getString("reference_facts_json")),
                        resultSet.getString("priority"),
                        resultSet.getInt("sort_order")
                ),
                versionId
        );
    }

    List<MetricDetails> listMetrics(long versionId) {
        return jdbcTemplate.query(
                """
                SELECT id, name, metric_type, configuration_json, weight, required_flag, sort_order
                FROM quality_eval_metric
                WHERE dataset_version_id = ?
                ORDER BY sort_order, id
                """,
                (resultSet, rowNumber) -> new MetricDetails(
                        resultSet.getLong("id"),
                        resultSet.getString("name"),
                        resultSet.getString("metric_type"),
                        fromJson(resultSet.getString("configuration_json"), RuleConfiguration.class),
                        resultSet.getInt("weight"),
                        resultSet.getBoolean("required_flag"),
                        resultSet.getInt("sort_order")
                ),
                versionId
        );
    }

    private List<CaseRunDetails> listCaseRuns(long experimentId) {
        return jdbcTemplate.query(
                """
                SELECT run.id, run.case_id, c.name AS case_name, c.user_input,
                       c.expected_answer, c.priority, run.status, run.response_text,
                       run.error_message, run.duration_ms, run.total_tokens,
                       run.citation_count, run.tool_names_json, run.score, run.passed,
                       run.trace_run_id, run.started_at, run.completed_at
                FROM quality_eval_case_run run
                JOIN quality_eval_case c ON c.id = run.case_id
                WHERE run.experiment_id = ?
                ORDER BY c.sort_order, c.id
                """,
                (resultSet, rowNumber) -> new CaseRunDetails(
                        resultSet.getLong("id"),
                        resultSet.getLong("case_id"),
                        resultSet.getString("case_name"),
                        resultSet.getString("user_input"),
                        resultSet.getString("expected_answer"),
                        resultSet.getString("priority"),
                        resultSet.getString("status"),
                        resultSet.getString("response_text"),
                        resultSet.getString("error_message"),
                        resultSet.getObject("duration_ms", Long.class),
                        resultSet.getObject("total_tokens", Integer.class),
                        resultSet.getInt("citation_count"),
                        fromStringList(resultSet.getString("tool_names_json")),
                        resultSet.getBigDecimal("score"),
                        resultSet.getObject("passed", Boolean.class),
                        resultSet.getObject("trace_run_id", Long.class),
                        toLocalDateTime(resultSet.getTimestamp("started_at")),
                        toLocalDateTime(resultSet.getTimestamp("completed_at")),
                        listScores(resultSet.getLong("id"))
                ),
                experimentId
        );
    }

    private List<ScoreDetails> listScores(long caseRunId) {
        return jdbcTemplate.query(
                """
                SELECT id, metric_id, metric_name, metric_type, score, passed, reason
                FROM quality_eval_score
                WHERE case_run_id = ?
                ORDER BY id
                """,
                (resultSet, rowNumber) -> new ScoreDetails(
                        resultSet.getLong("id"),
                        resultSet.getLong("metric_id"),
                        resultSet.getString("metric_name"),
                        resultSet.getString("metric_type"),
                        resultSet.getBigDecimal("score"),
                        resultSet.getBoolean("passed"),
                        resultSet.getString("reason")
                ),
                caseRunId
        );
    }

    private String experimentSummarySql() {
        return """
                SELECT experiment.id, experiment.dataset_version_id, dataset.id AS dataset_id,
                       dataset.name AS dataset_name, version.version_no,
                       experiment.agent_id, agent.name AS agent_name, experiment.name,
                       experiment.status, experiment.total_cases, experiment.completed_cases,
                       experiment.passed_cases, experiment.average_score, experiment.error_message,
                       experiment.created_at, experiment.started_at, experiment.completed_at
                FROM quality_eval_experiment experiment
                JOIN quality_eval_dataset_version version ON version.id = experiment.dataset_version_id
                JOIN quality_eval_dataset dataset ON dataset.id = version.dataset_id
                JOIN agent_config agent ON agent.id = experiment.agent_id
                """;
    }

    private ExperimentSummary mapExperimentSummary(java.sql.ResultSet resultSet, int rowNumber)
            throws java.sql.SQLException {
        return new ExperimentSummary(
                resultSet.getLong("id"),
                resultSet.getLong("dataset_version_id"),
                resultSet.getLong("dataset_id"),
                resultSet.getString("dataset_name"),
                resultSet.getInt("version_no"),
                resultSet.getLong("agent_id"),
                resultSet.getString("agent_name"),
                resultSet.getString("name"),
                resultSet.getString("status"),
                resultSet.getInt("total_cases"),
                resultSet.getInt("completed_cases"),
                resultSet.getInt("passed_cases"),
                resultSet.getBigDecimal("average_score"),
                resultSet.getString("error_message"),
                toLocalDateTime(resultSet.getTimestamp("created_at")),
                toLocalDateTime(resultSet.getTimestamp("started_at")),
                toLocalDateTime(resultSet.getTimestamp("completed_at"))
        );
    }

    private long requiredKey(KeyHolder keys, String type) {
        Number value = keys.getKey();
        if (value == null) {
            throw new IllegalStateException(type + "创建后未返回 ID");
        }
        return value.longValue();
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        }
        catch (JsonProcessingException error) {
            throw new IllegalArgumentException("评测配置无法序列化", error);
        }
    }

    private <T> T fromJson(String value, Class<T> type) {
        try {
            return objectMapper.readValue(value, type);
        }
        catch (JsonProcessingException error) {
            throw new IllegalStateException("评测配置无法读取", error);
        }
    }

    private List<String> fromStringList(String value) {
        try {
            return value == null ? List.of() : objectMapper.readValue(value, STRING_LIST);
        }
        catch (JsonProcessingException error) {
            throw new IllegalStateException("评测列表配置无法读取", error);
        }
    }

    private String normalizeNullable(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private String limit(String value, int maxLength) {
        String normalized = value == null ? "未知错误" : value;
        return normalized.length() <= maxLength ? normalized : normalized.substring(0, maxLength);
    }

    private LocalDateTime toLocalDateTime(Timestamp value) {
        return value == null ? null : value.toLocalDateTime();
    }
}
