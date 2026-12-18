package com.example.lesson01.agent.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateSystemPromptRequest(
        @NotBlank(message = "系统提示词不能为空")
        @Size(max = 20000, message = "系统提示词不能超过 20000 个字符")
        String systemPrompt
) {
}
