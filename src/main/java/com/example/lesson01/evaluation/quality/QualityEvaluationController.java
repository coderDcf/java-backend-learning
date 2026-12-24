package com.example.lesson01.evaluation.quality;

import com.example.lesson01.evaluation.quality.QualityEvaluationModels.CreateExperimentRequest;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.DatasetDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.DatasetSummary;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ExperimentDetails;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.ExperimentSummary;
import com.example.lesson01.evaluation.quality.QualityEvaluationModels.SaveDatasetRequest;
import com.example.lesson01.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/quality-evaluations")
public class QualityEvaluationController {
    private final QualityEvaluationService service;
    private final QualityEvaluationDispatcher dispatcher;

    public QualityEvaluationController(
            QualityEvaluationService service,
            QualityEvaluationDispatcher dispatcher
    ) {
        this.service = service;
        this.dispatcher = dispatcher;
    }

    @GetMapping(value = "/datasets", params = "!datasetId")
    public ApiResponse<List<DatasetSummary>> listDatasets() {
        return ApiResponse.success(HttpStatus.OK, "查询成功", service.listDatasets());
    }

    @GetMapping(value = "/datasets", params = "datasetId")
    public ApiResponse<DatasetDetails> getDataset(@RequestParam long datasetId) {
        return ApiResponse.success(HttpStatus.OK, "查询成功", service.getDataset(datasetId));
    }

    @PostMapping("/datasets")
    public ApiResponse<DatasetDetails> createDataset(@Valid @RequestBody SaveDatasetRequest request) {
        return ApiResponse.success(HttpStatus.CREATED, "测试集已创建", service.createDataset(request));
    }

    @PutMapping("/datasets")
    public ApiResponse<DatasetDetails> createDatasetVersion(
            @RequestParam long datasetId,
            @Valid @RequestBody SaveDatasetRequest request
    ) {
        return ApiResponse.success(
                HttpStatus.OK,
                "测试集新版本已创建",
                service.createDatasetVersion(datasetId, request)
        );
    }

    @GetMapping(value = "/experiments", params = "!experimentId")
    public ApiResponse<List<ExperimentSummary>> listExperiments(@RequestParam long agentId) {
        return ApiResponse.success(HttpStatus.OK, "查询成功", service.listExperiments(agentId));
    }

    @GetMapping(value = "/experiments", params = "experimentId")
    public ApiResponse<ExperimentDetails> getExperiment(
            @RequestParam long agentId,
            @RequestParam long experimentId
    ) {
        return ApiResponse.success(
                HttpStatus.OK,
                "查询成功",
                service.getExperiment(agentId, experimentId)
        );
    }

    @PostMapping("/experiments")
    public ApiResponse<ExperimentSummary> createExperiment(
            @Valid @RequestBody CreateExperimentRequest request
    ) {
        ExperimentSummary experiment = service.createExperiment(request);
        dispatcher.submit(experiment.id());
        return ApiResponse.success(HttpStatus.ACCEPTED, "评测批次已提交", experiment);
    }
}
