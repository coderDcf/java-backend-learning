package com.example.lesson01.knowledge;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeRelevanceRankerTest {
    private final KnowledgeRelevanceRanker ranker = new KnowledgeRelevanceRanker(
            KnowledgeProperties.Relevance.defaults()
    );

    @Test
    void shouldRerankLexicallyRelevantResultAboveHigherVectorNoise() {
        KnowledgeSearchResult noise = result(
                1,
                "召唤师峡谷包含三条兵线和野区。",
                0.68
        );
        KnowledgeSearchResult relevant = result(
                2,
                "Spring 事务传播机制决定嵌套方法如何加入现有事务。",
                0.58
        );

        KnowledgeRelevanceRanker.Assessment assessment = ranker.assess(
                "Spring 事务传播机制",
                List.of(noise, relevant)
        );

        assertThat(assessment.accepted()).containsExactly(relevant);
        assertThat(assessment.decision()).isEqualTo("ACCEPTED_HYBRID");
        assertThat(assessment.ranked().getFirst().result()).isEqualTo(relevant);
    }

    @Test
    void shouldAcceptStrongSemanticMatchWithoutLexicalOverlap() {
        KnowledgeSearchResult semanticMatch = result(
                1,
                "服务操作必须满足原子性要求。",
                0.82
        );

        KnowledgeRelevanceRanker.Assessment assessment = ranker.assess(
                "transaction rollback behavior",
                List.of(semanticMatch)
        );

        assertThat(assessment.accepted()).containsExactly(semanticMatch);
        assertThat(assessment.decision()).isEqualTo("ACCEPTED_STRONG_VECTOR");
    }

    @Test
    void shouldRejectLowConfidenceVectorNoise() {
        KnowledgeRelevanceRanker.Assessment assessment = ranker.assess(
                "Spring Bean 生命周期",
                List.of(result(1, "英雄联盟排位赛规则。", 0.55))
        );

        assertThat(assessment.accepted()).isEmpty();
        assertThat(assessment.decision()).isEqualTo("LOW_CONFIDENCE");
    }

    @Test
    void shouldRecognizeSingleCharacterChineseDomainTerms() {
        KnowledgeSearchResult relevant = result(1, "锁用于协调多个线程对共享资源的访问。", 0.58);

        KnowledgeRelevanceRanker.Assessment assessment = ranker.assess(
                "锁是什么",
                List.of(relevant)
        );

        assertThat(assessment.accepted()).containsExactly(relevant);
        assertThat(assessment.decision()).isEqualTo("ACCEPTED_HYBRID");
    }

    @Test
    void shouldRejectWeakAmbiguousResultsWithNoClearTopMatch() {
        String query = "alpha beta gamma delta epsilon zeta eta theta iota kappa";
        KnowledgeSearchResult first = result(1, "alpha reference", 0.59);
        KnowledgeSearchResult second = result(2, "alpha appendix", 0.588);

        KnowledgeRelevanceRanker.Assessment assessment = ranker.assess(
                query,
                List.of(first, second)
        );

        assertThat(assessment.accepted()).isEmpty();
        assertThat(assessment.decision()).isEqualTo("AMBIGUOUS_WEAK_MATCH");
        assertThat(assessment.topScoreGap()).isLessThan(0.02);
    }

    @Test
    void shouldExposeRelevanceDiagnosticsForEvaluationTrace() {
        KnowledgeRelevanceRanker.Assessment assessment = ranker.assess(
                "Gank 是什么",
                List.of(result(7, "Gank 是突然支援某条兵线。", 0.61))
        );

        assertThat(assessment.traceDetails())
                .containsEntry("decision", "ACCEPTED_HYBRID")
                .containsKeys("topScoreGap", "rankings");
    }

    private KnowledgeSearchResult result(long id, String excerpt, double vectorScore) {
        return new KnowledgeSearchResult(
                id,
                id,
                "文档-" + id + ".md",
                null,
                null,
                excerpt,
                100,
                vectorScore
        );
    }
}
