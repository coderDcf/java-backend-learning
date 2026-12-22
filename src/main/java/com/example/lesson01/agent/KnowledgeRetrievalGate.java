package com.example.lesson01.agent;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class KnowledgeRetrievalGate {
    private static final Pattern EXPLICIT_KNOWLEDGE_REFERENCE = Pattern.compile(
            "知识库|内部文档|内部资料|公司文档|公司资料|企业文档|产品手册"
    );
    private static final Pattern DOCUMENT_INSTRUCTION = Pattern.compile(
            "(根据|按照|参照|查阅|查询|检索|结合).{0,16}(文档|资料|手册|规范|制度|政策|说明书|faq)"
                    + "|(文档|资料|手册|规范|制度|政策|说明书|faq)(中|里|内).{0,16}(怎么|如何|是否|规定|要求|说明)"
    );
    private static final Pattern CONVERSATIONAL_ONLY = Pattern.compile(
            "^((你好|您好|hi|hello|嗨|早上好|下午好|晚上好|谢谢|多谢|感谢|好的|好|ok|okay|收到|明白了|知道了|不用了|没事了|再见)[!！。.,，\\s]*)+$",
            Pattern.CASE_INSENSITIVE
    );
    private static final String TRANSFORM_ACTIONS =
            "翻译|改写|润色|校对|扩写|缩写|格式化|转换|整理|总结|提炼";
    private static final Pattern ACTION_THEN_PROVIDED_CONTENT = Pattern.compile(
            "^(请\\s*)?(帮我\\s*)?(" + TRANSFORM_ACTIONS + ").{0,12}(以下|下面|这段|这份|上述|上面)"
    );
    private static final Pattern PROVIDED_CONTENT_THEN_ACTION = Pattern.compile(
            "^(请\\s*)?(把|将)?\\s*(以下|下面|这段|这份|上述|上面).{0,20}(" + TRANSFORM_ACTIONS + ")"
    );
    private static final Pattern ACTION_WITH_INLINE_CONTENT = Pattern.compile(
            "^(请\\s*)?(帮我\\s*)?(" + TRANSFORM_ACTIONS + ").{0,12}[：:\\n].+"
    );

    public Decision decide(List<Long> knowledgeBaseIds, String query) {
        if (knowledgeBaseIds == null || knowledgeBaseIds.isEmpty()) {
            return Decision.skip("NO_BOUND_KNOWLEDGE_BASE");
        }

        String normalized = normalize(query);
        if (normalized.isEmpty()) {
            return Decision.skip("EMPTY_QUERY");
        }
        if (EXPLICIT_KNOWLEDGE_REFERENCE.matcher(normalized).find()
                || DOCUMENT_INSTRUCTION.matcher(normalized).find()) {
            return Decision.retrieve("EXPLICIT_KNOWLEDGE_REQUEST");
        }
        if (CONVERSATIONAL_ONLY.matcher(normalized).matches()) {
            return Decision.skip("CONVERSATIONAL_ONLY");
        }
        if (ACTION_THEN_PROVIDED_CONTENT.matcher(normalized).find()
                || PROVIDED_CONTENT_THEN_ACTION.matcher(normalized).find()
                || ACTION_WITH_INLINE_CONTENT.matcher(normalized).find()) {
            return Decision.skip("SELF_CONTAINED_TRANSFORMATION");
        }
        return Decision.retrieve("UNCERTAIN_DEFAULT");
    }

    private String normalize(String query) {
        return query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
    }

    public record Decision(boolean shouldRetrieve, String reason) {
        private static Decision retrieve(String reason) {
            return new Decision(true, reason);
        }

        private static Decision skip(String reason) {
            return new Decision(false, reason);
        }
    }
}
