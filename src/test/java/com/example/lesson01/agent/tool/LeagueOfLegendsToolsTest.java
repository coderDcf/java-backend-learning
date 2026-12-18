package com.example.lesson01.agent.tool;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LeagueOfLegendsToolsTest {
    private final LeagueOfLegendsTools tools = new LeagueOfLegendsTools();

    @Test
    void shouldDescribePositionUsingChineseAndEnglishAliases() {
        assertThat(tools.getPositionGuide("打野").responsibilities())
                .contains("规划野怪路线");
        assertThat(tools.getPositionGuide("ADC").position())
                .isEqualTo("下路");
    }

    @Test
    void shouldDescribeMatchPhase() {
        assertThat(tools.getMatchPhaseGuide("后期").primaryObjectives())
                .contains("争夺男爵和远古巨龙");
    }

    @Test
    void shouldExplainKnownAndUnknownTerms() {
        assertThat(tools.explainTerm("gank").found()).isTrue();
        assertThat(tools.explainTerm("gank").term()).isEqualTo("Gank");
        assertThat(tools.explainTerm("未知术语").found()).isFalse();
        assertThat(tools.explainTerm("未知术语").relatedTerms()).contains("补刀", "视野");
    }

    @Test
    void shouldRejectUnsupportedPosition() {
        assertThatThrownBy(() -> tools.getPositionGuide("自由人"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("可选值");
    }
}
