package com.example.lesson01.evaluation;

import com.example.lesson01.agent.runtime.AgentRuntimeService;
import com.example.lesson01.web.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.example.lesson01.evaluation.EvaluationModels.RunDetails;
import static com.example.lesson01.evaluation.EvaluationModels.RunPage;

@RestController
@RequestMapping("/api/evaluations")
public class EvaluationController {
    private final EvaluationTraceService evaluationTraceService;
    private final AgentRuntimeService agentRuntimeService;

    public EvaluationController(
            EvaluationTraceService evaluationTraceService,
            AgentRuntimeService agentRuntimeService
    ) {
        this.evaluationTraceService = evaluationTraceService;
        this.agentRuntimeService = agentRuntimeService;
    }

    @GetMapping(value = "/runs", params = "!runId")
    public ApiResponse<RunPage> listRuns(
            @RequestParam long agentId,
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize
    ) {
        agentRuntimeService.get(agentId);
        return ApiResponse.success(
                HttpStatus.OK,
                "查询成功",
                evaluationTraceService.listRuns(agentId, query, status, page, pageSize)
        );
    }

    @GetMapping(value = "/runs", params = "runId")
    public ApiResponse<RunDetails> getRun(
            @RequestParam long agentId,
            @RequestParam long runId
    ) {
        agentRuntimeService.get(agentId);
        return ApiResponse.success(
                HttpStatus.OK,
                "查询成功",
                evaluationTraceService.getRun(agentId, runId)
        );
    }
}
