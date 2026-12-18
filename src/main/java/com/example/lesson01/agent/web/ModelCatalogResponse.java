package com.example.lesson01.agent.web;

import com.example.lesson01.agent.model.ModelOption;

import java.util.List;

public record ModelCatalogResponse(
        String currentModel,
        List<ModelOption> models
) {
}
