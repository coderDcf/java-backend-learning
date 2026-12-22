package com.example.lesson01.agent;

import com.example.lesson01.knowledge.KnowledgeSearchResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeContextBudgeterTest {
    private final KnowledgeContextBudgeter budgeter = new KnowledgeContextBudgeter();

    @Test
    void shouldSelectRankedCitationsWithinBudget() {
        KnowledgeSearchResult first = citation(1, "第一段", 100, 0.95);
        KnowledgeSearchResult second = citation(2, "第二段", 100, 0.90);

        KnowledgeContextBudgeter.Selection selection = budgeter.select(
                List.of(first, second),
                180
        );

        assertThat(selection.citations()).containsExactly(first);
        assertThat(selection.estimatedTokens()).isPositive().isLessThanOrEqualTo(180);
        assertThat(budgeter.render(selection.citations()))
                .contains("[知识库参考资料]")
                .contains("[1] 来源：文档-1.md")
                .doesNotContain("文档-2.md");
    }

    @Test
    void shouldReturnNoContextWhenHighestRankedCitationExceedsBudget() {
        KnowledgeContextBudgeter.Selection selection = budgeter.select(
                List.of(citation(1, "很长的内容", 600, 0.95)),
                200
        );

        assertThat(selection.citations()).isEmpty();
        assertThat(selection.estimatedTokens()).isZero();
    }

    @Test
    void shouldIncludePromptAndSourceOverheadInEstimate() {
        KnowledgeContextBudgeter.Selection selection = budgeter.select(
                List.of(citation(1, "正文", 20, 0.95)),
                200
        );

        assertThat(selection.estimatedTokens()).isGreaterThan(20);
    }

    private KnowledgeSearchResult citation(long id, String excerpt, int tokenCount, double score) {
        return new KnowledgeSearchResult(
                id,
                id,
                "文档-" + id + ".md",
                null,
                null,
                excerpt,
                tokenCount,
                score
        );
    }
}
