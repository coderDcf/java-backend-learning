package com.example.lesson01.knowledge;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateKnowledgeBaseRequest(
        @NotBlank(message = "知识库名称不能为空")
        @Size(max = 160, message = "知识库名称不能超过 160 个字符") String name,
        @Size(max = 500, message = "知识库说明不能超过 500 个字符") String description
) {
}
