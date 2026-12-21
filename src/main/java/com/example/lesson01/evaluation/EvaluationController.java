package com.example.lesson01.evaluation;

import com.example.lesson01.web.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.example.lesson01.evaluation.EvaluationModels.RunDetails;
import static com.example.lesson01.evaluation.EvaluationModels.RunSummary;

@RestController
@RequestMapping("/api/evaluations")
public class EvaluationController {
    private final EvaluationTraceService evaluationTraceService;

    public EvaluationController(EvaluationTraceService evaluationTraceService) {
        this.evaluationTraceService = evaluationTraceService;
    }

    @GetMapping("/runs")
    public ApiResponse<List<RunSummary>> listRuns(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String status
    ) {
        return ApiResponse.success(
                HttpStatus.OK,
                "查询成功",
                evaluationTraceService.listRuns(query, status)
        );
    }

    @GetMapping("/runs/{runId}")
    public ApiResponse<RunDetails> getRun(@PathVariable long runId) {
        return ApiResponse.success(
                HttpStatus.OK,
                "查询成功",
                evaluationTraceService.getRun(runId)
        );
    }
}
