package com.example.lesson01.agent.management;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UpdateAgentRequest(
        @NotBlank(message = "Agent 标识不能为空")
        @Size(min = 3, max = 100, message = "Agent 标识长度应为 3 到 100 个字符")
        @Pattern(
                regexp = "[a-z0-9]+(?:-[a-z0-9]+)*",
                message = "Agent 标识只能包含小写字母、数字和单个连字符"
        )
        String slug,
        @NotBlank(message = "Agent 名称不能为空")
        @Size(max = 120, message = "Agent 名称不能超过 120 个字符")
        String name,
        @Size(max = 500, message = "Agent 说明不能超过 500 个字符")
        String description,
        @NotBlank(message = "系统提示词不能为空")
        @Size(max = 20000, message = "系统提示词不能超过 20000 个字符")
        String systemPrompt,
        @NotBlank(message = "模型名称不能为空")
        @Size(max = 120, message = "模型名称不能超过 120 个字符")
        @Pattern(regexp = "[A-Za-z0-9._-]+", message = "模型名称格式不正确")
        String modelName,
        @Min(value = AgentRagSettings.MIN_CONTEXT_TOKEN_BUDGET, message = "RAG 上下文预算不能小于 200 Token")
        @Max(value = AgentRagSettings.MAX_CONTEXT_TOKEN_BUDGET, message = "RAG 上下文预算不能大于 8000 Token")
        Integer ragContextTokenBudget,
        List<Long> knowledgeBaseIds,
        List<String> toolNames,
        List<String> mcpServerKeys,
        List<Long> skillIds,
        @NotNull(message = "Agent 状态不能为空")
        Boolean active
) {
}
