package com.example.lesson01.agent.skill;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SkillPromptComposerTest {
    private final SkillPromptComposer composer = new SkillPromptComposer();

    @Test
    void shouldComposeMultipleSkillsInProvidedPriorityOrder() {
        String prompt = composer.compose("基础规则", List.of(
                new SkillRuntimeConfig(2, "architecture-review", "架构审查", "检查边界", "先检查依赖方向。", 10),
                new SkillRuntimeConfig(1, "code-review", "代码审查", "检查代码", "列出缺陷和修复建议。", 20)
        ));

        assertThat(prompt)
                .startsWith("基础规则")
                .contains("[启用的 Skill]")
                .contains("Skill: 架构审查 (architecture-review)")
                .contains("Skill: 代码审查 (code-review)");
        assertThat(prompt.indexOf("architecture-review"))
                .isLessThan(prompt.indexOf("code-review"));
    }

    @Test
    void shouldRejectExcessiveCombinedInstructions() {
        String oversized = "x".repeat(40001);
        assertThatThrownBy(() -> composer.compose("基础规则", List.of(
                new SkillRuntimeConfig(1, "oversized", "超长指令", "测试", oversized, 1)
        )))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("40000");
    }
}
