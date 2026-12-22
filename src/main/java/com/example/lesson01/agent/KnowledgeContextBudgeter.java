package com.example.lesson01.agent;

import com.example.lesson01.knowledge.KnowledgeSearchResult;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class KnowledgeContextBudgeter {
    private static final String CONTEXT_HEADER = "\n\n[知识库参考资料]\n"
            + "请只选用与问题相关的片段，并在使用资料的结论后标注对应的 [序号]。\n";

    public Selection select(List<KnowledgeSearchResult> candidates, int tokenBudget) {
        if (candidates == null || candidates.isEmpty() || tokenBudget <= 0) {
            return new Selection(List.of(), 0);
        }

        List<KnowledgeSearchResult> selected = new ArrayList<>();
        int estimatedTokens = estimateTokens(CONTEXT_HEADER);
        for (KnowledgeSearchResult candidate : candidates) {
            int candidateTokens = estimateCitationTokens(candidate, selected.size() + 1);
            if (estimatedTokens + candidateTokens > tokenBudget) {
                break;
            }
            selected.add(candidate);
            estimatedTokens += candidateTokens;
        }
        return selected.isEmpty()
                ? new Selection(List.of(), 0)
                : new Selection(List.copyOf(selected), estimatedTokens);
    }

    public String render(List<KnowledgeSearchResult> citations) {
        StringBuilder context = new StringBuilder(CONTEXT_HEADER);
        for (int index = 0; index < citations.size(); index++) {
            KnowledgeSearchResult citation = citations.get(index);
            context.append(citationPrefix(citation, index + 1))
                    .append(citation.excerpt())
                    .append("\n\n");
        }
        return context.toString();
    }

    private int estimateCitationTokens(KnowledgeSearchResult citation, int citationNumber) {
        int contentTokens = citation.tokenCount() == null || citation.tokenCount() <= 0
                ? estimateTokens(citation.excerpt())
                : Math.max(citation.tokenCount(), estimateTokens(citation.excerpt()));
        return estimateTokens(citationPrefix(citation, citationNumber))
                + contentTokens
                + estimateTokens("\n\n");
    }

    private String citationPrefix(KnowledgeSearchResult citation, int citationNumber) {
        return "[" + citationNumber + "] 来源：" + citation.fileName() + "\n";
    }

    private int estimateTokens(String content) {
        if (content == null || content.isEmpty()) {
            return 0;
        }
        int codePoints = content.codePointCount(0, content.length());
        return Math.max(1, (codePoints + 1) / 2);
    }

    public record Selection(
            List<KnowledgeSearchResult> citations,
            int estimatedTokens
    ) {
    }
}
