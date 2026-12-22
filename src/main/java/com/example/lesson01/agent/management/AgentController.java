package com.example.lesson01.agent.management;

import com.example.lesson01.web.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.List;

@RestController
@RequestMapping("/api/agents")
public class AgentController {
    private final AgentManagementService service;

    public AgentController(AgentManagementService service) {
        this.service = service;
    }

    @GetMapping(params = "!agentId")
    public ApiResponse<List<AgentDetails>> list() {
        return ApiResponse.success(HttpStatus.OK, "查询成功", service.list());
    }

    @GetMapping(params = "agentId")
    public ApiResponse<AgentDetails> get(@RequestParam long agentId) {
        return ApiResponse.success(HttpStatus.OK, "查询成功", service.get(agentId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AgentDetails> create(@Valid @RequestBody CreateAgentRequest request) {
        return ApiResponse.success(HttpStatus.CREATED, "Agent 已创建", service.create(request));
    }

    @PutMapping
    public ApiResponse<AgentDetails> update(
            @RequestParam long agentId,
            @Valid @RequestBody UpdateAgentRequest request
    ) {
        return ApiResponse.success(HttpStatus.OK, "Agent 已更新", service.update(agentId, request));
    }

    @PatchMapping("/status")
    public ApiResponse<AgentDetails> updateStatus(
            @RequestParam long agentId,
            @Valid @RequestBody UpdateAgentStatusRequest request
    ) {
        AgentDetails agent = service.updateStatus(agentId, request.active());
        return ApiResponse.success(HttpStatus.OK, agent.active() ? "Agent 已启用" : "Agent 已停用", agent);
    }

    @DeleteMapping
    public ApiResponse<Void> delete(@RequestParam long agentId) {
        service.delete(agentId);
        return ApiResponse.success(HttpStatus.OK, "Agent 已删除");
    }
}
