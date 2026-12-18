package com.example.lesson01.agent.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SelectModelRequest(
        @NotBlank(message = "模型名称不能为空")
        @Size(max = 120, message = "模型名称不能超过 120 个字符")
        String model
) {
}
