package com.example.lesson01.web;

import com.example.lesson01.domain.TaskStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UpdateTaskStatusRequest(
        @NotNull(message = "任务 ID 不能为空")
        @Positive(message = "任务 ID 必须为正数")
        Long id,
        @NotNull(message = "任务状态不能为空")
        TaskStatus status
) {
}
