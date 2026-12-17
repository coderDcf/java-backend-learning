package com.example.lesson01.web;

import jakarta.validation.constraints.NotBlank;

public record CreateTaskRequest(
        @NotBlank(message = "任务标题不能为空") String title,
        String description
) {
}
