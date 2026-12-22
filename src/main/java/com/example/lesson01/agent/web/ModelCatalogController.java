package com.example.lesson01.agent.web;

import com.example.lesson01.agent.model.ModelCatalogService;
import com.example.lesson01.agent.model.ModelOption;
import com.example.lesson01.web.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/assistant/models")
public class ModelCatalogController {
    private final ModelCatalogService modelCatalogService;

    public ModelCatalogController(ModelCatalogService modelCatalogService) {
        this.modelCatalogService = modelCatalogService;
    }

    @GetMapping
    public ApiResponse<List<ModelOption>> models(
            @RequestParam(defaultValue = "false") boolean refresh
    ) {
        return ApiResponse.success(
                HttpStatus.OK,
                "查询成功",
                modelCatalogService.availableModels(refresh)
        );
    }
}
