package com.example.lesson01.agent.skill;

import jakarta.validation.constraints.NotNull;

public record UpdateSkillStatusRequest(
        @NotNull(message = "Skill 状态不能为空") Boolean active
) {
}
