package com.example.lesson01.knowledge;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record KnowledgeSearchRequest(
        @NotBlank(message = "检索问题不能为空") String query,
        @Min(value = 1, message = "topK 不能小于 1")
        @Max(value = 20, message = "topK 不能大于 20") Integer topK,
        @Min(value = 0, message = "相似度阈值不能小于 0")
        @Max(value = 1, message = "相似度阈值不能大于 1") Double similarityThreshold
) {
}
