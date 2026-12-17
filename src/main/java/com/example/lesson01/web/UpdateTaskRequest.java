package com.example.lesson01.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UpdateTaskRequest(
        @NotNull(message = "任务 ID 不能为空")
        @Positive(message = "任务 ID 必须为正数")
        Long id,
        @NotBlank(message = "任务标题不能为空") String title,
        String description
) {
}
