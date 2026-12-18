package com.example.lesson01.agent.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AssistantMessageRequest(
        @NotBlank(message = "sessionId 不能为空")
        @Pattern(regexp = "[A-Za-z0-9_-]{8,64}", message = "sessionId 格式不正确")
        String sessionId,
        @NotBlank(message = "taskId 不能为空")
        @Pattern(regexp = "[A-Za-z0-9_-]{8,64}", message = "taskId 格式不正确")
        String taskId,
        @NotBlank(message = "消息不能为空")
        @Size(max = 4000, message = "消息不能超过 4000 个字符")
        String message
) {
}
