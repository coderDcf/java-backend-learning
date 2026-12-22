package com.example.lesson01.agent.skill;

import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class SkillPromptComposer {
    private static final int MAX_SKILL_INSTRUCTION_CHARS = 40000;

    public String compose(String systemPrompt, List<SkillRuntimeConfig> skills) {
        if (skills == null || skills.isEmpty()) {
            return systemPrompt;
        }

        int instructionChars = skills.stream()
                .mapToInt(skill -> skill.instructions().length())
                .sum();
        if (instructionChars > MAX_SKILL_INSTRUCTION_CHARS) {
            throw new IllegalStateException("已绑定 Skill 的指令总长度超过 40000 个字符");
        }

        StringBuilder prompt = new StringBuilder(systemPrompt.strip());
        prompt.append("\n\n[启用的 Skill]\n");
        for (SkillRuntimeConfig skill : skills) {
            prompt.append("\nSkill: ").append(skill.name())
                    .append(" (").append(skill.key()).append(")\n")
                    .append("用途: ").append(skill.description()).append("\n")
                    .append("执行指令:\n")
                    .append(skill.instructions().strip())
                    .append("\n");
        }
        return prompt.toString();
    }
}
