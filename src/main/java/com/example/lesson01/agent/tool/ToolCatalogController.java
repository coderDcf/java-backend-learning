package com.example.lesson01.agent.tool;

import com.example.lesson01.web.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/tools")
public class ToolCatalogController {
    private final LocalToolRegistry localToolRegistry;

    public ToolCatalogController(LocalToolRegistry localToolRegistry) {
        this.localToolRegistry = localToolRegistry;
    }

    @GetMapping
    public ApiResponse<List<ToolDefinitionDetails>> list() {
        return ApiResponse.success(HttpStatus.OK, "查询成功", localToolRegistry.definitions());
    }
}
