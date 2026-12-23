package com.example.lesson01.agent.skill;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateSkillRequest(
        @NotBlank(message = "Skill 标识不能为空")
        @Size(min = 3, max = 100, message = "Skill 标识长度应为 3 到 100 个字符")
        @Pattern(
                regexp = "[a-z0-9]+(?:-[a-z0-9]+)*",
                message = "Skill 标识只能包含小写字母、数字和单个连字符"
        )
        String key,
        @NotBlank(message = "Skill 名称不能为空")
        @Size(max = 160, message = "Skill 名称不能超过 160 个字符")
        String name,
        @NotBlank(message = "Skill 说明不能为空")
        @Size(max = 500, message = "Skill 说明不能超过 500 个字符")
        String description,
        @NotBlank(message = "Skill 指令不能为空")
        @Size(max = 20000, message = "Skill 指令不能超过 20000 个字符")
        String instructions,
        @Size(max = 20, message = "意图示例不能超过 20 条")
        List<@NotBlank(message = "意图示例不能为空") @Size(max = 500, message = "单条意图示例不能超过 500 个字符") String> intentExamples,
        @Size(max = 20, message = "依赖工具不能超过 20 个")
        List<@NotBlank(message = "依赖工具名称不能为空") @Size(max = 160, message = "工具名称不能超过 160 个字符") String> requiredToolNames,
        @Size(max = 20, message = "依赖 MCP 服务不能超过 20 个")
        List<@NotBlank(message = "依赖 MCP 服务标识不能为空") @Size(max = 100, message = "MCP 服务标识不能超过 100 个字符") String> requiredMcpServerKeys,
        @NotNull(message = "Skill 优先级不能为空")
        @Min(value = 0, message = "Skill 优先级不能小于 0")
        @Max(value = 1000, message = "Skill 优先级不能大于 1000")
        Integer priority,
        @NotNull(message = "Skill 状态不能为空")
        Boolean active
) {
}
