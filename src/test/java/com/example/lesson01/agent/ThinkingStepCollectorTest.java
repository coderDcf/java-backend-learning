package com.example.lesson01.agent;

import com.example.lesson01.agent.tool.ToolExecutionDetails;
import com.example.lesson01.knowledge.KnowledgeSearchResult;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class ThinkingStepCollectorTest {
    @Test
    void shouldKeepKnowledgeReasoningAndToolInArrivalOrder() {
        ThinkingStepCollector collector = new ThinkingStepCollector();
        KnowledgeTraceDetails knowledge = KnowledgeTraceDetails.started("knowledge-1", "什么是 Gank");

        collector.accept(AssistantReplyEvent.knowledge("knowledge.started", knowledge));
        collector.accept(AssistantReplyEvent.citation(new KnowledgeSearchResult(
                11,
                7,
                "术语.md",
                2,
                "Gank",
                "Gank 指突然支援某条兵线。",
                12,
                0.92
        )));
        collector.accept(AssistantReplyEvent.knowledge(
                "knowledge.completed",
                knowledge.completed(1, 18)
        ));
        collector.accept(AssistantReplyEvent.reasoningDelta("先参考术语资料。"));

        ToolExecutionDetails tool = ToolExecutionDetails.started(
                9,
                "explain_lol_term",
                "{\"term\":\"Gank\"}",
                LocalDateTime.now()
        );
        collector.accept(AssistantReplyEvent.toolStarted(tool));
        collector.accept(AssistantReplyEvent.toolCompleted(tool.completed("{}", 5)));

        assertThat(collector.steps()).extracting(ThinkingStepDetails::type)
                .containsExactly("KNOWLEDGE", "REASONING", "TOOL");
        assertThat(collector.steps().getFirst().citations()).hasSize(1);
        assertThat(collector.steps().getLast().tool().status()).isEqualTo("SUCCESS");
    }
}
