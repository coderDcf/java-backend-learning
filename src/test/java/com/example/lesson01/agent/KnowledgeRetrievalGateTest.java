package com.example.lesson01.agent;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeRetrievalGateTest {
    private final KnowledgeRetrievalGate gate = new KnowledgeRetrievalGate();

    @Test
    void shouldSkipWhenAgentHasNoBoundKnowledgeBase() {
        KnowledgeRetrievalGate.Decision decision = gate.decide(List.of(), "根据知识库回答");

        assertThat(decision.shouldRetrieve()).isFalse();
        assertThat(decision.reason()).isEqualTo("NO_BOUND_KNOWLEDGE_BASE");
    }

    @Test
    void shouldRetrieveForExplicitKnowledgeRequests() {
        assertThat(gate.decide(List.of(1L), "请根据知识库回答退款规则").shouldRetrieve()).isTrue();
        assertThat(gate.decide(List.of(1L), "按照员工手册，年假怎么计算？").shouldRetrieve()).isTrue();
        assertThat(gate.decide(List.of(1L), "制度里是否规定了审批时限？").shouldRetrieve()).isTrue();
        assertThat(gate.decide(List.of(1L), "请查阅 FAQ 后回答").shouldRetrieve()).isTrue();
    }

    @Test
    void shouldSkipPureConversation() {
        assertThat(gate.decide(List.of(1L), "你好！").reason()).isEqualTo("CONVERSATIONAL_ONLY");
        assertThat(gate.decide(List.of(1L), "收到，谢谢").shouldRetrieve()).isFalse();
    }

    @Test
    void shouldSkipTransformationsOfUserProvidedContent() {
        assertThat(gate.decide(List.of(1L), "请翻译以下内容：hello").reason())
                .isEqualTo("SELF_CONTAINED_TRANSFORMATION");
        assertThat(gate.decide(List.of(1L), "把下面这段文字润色一下：测试内容").shouldRetrieve())
                .isFalse();
        assertThat(gate.decide(List.of(1L), "翻译成英文：今天下雨了").shouldRetrieve())
                .isFalse();
    }

    @Test
    void explicitKnowledgeRequestShouldTakePriorityOverTransformationRule() {
        KnowledgeRetrievalGate.Decision decision = gate.decide(
                List.of(1L),
                "请总结知识库里的退款规定"
        );

        assertThat(decision.shouldRetrieve()).isTrue();
        assertThat(decision.reason()).isEqualTo("EXPLICIT_KNOWLEDGE_REQUEST");
    }

    @Test
    void shouldRetrieveWhenRulesAreUncertain() {
        KnowledgeRetrievalGate.Decision decision = gate.decide(List.of(1L), "HashMap 为什么线程不安全？");

        assertThat(decision.shouldRetrieve()).isTrue();
        assertThat(decision.reason()).isEqualTo("UNCERTAIN_DEFAULT");
    }
}
