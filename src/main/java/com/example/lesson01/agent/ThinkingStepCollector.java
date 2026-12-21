package com.example.lesson01.agent;

import com.example.lesson01.agent.tool.ToolExecutionDetails;

import java.util.ArrayList;
import java.util.List;

public class ThinkingStepCollector {
    private final List<ThinkingStepDetails> steps = new ArrayList<>();
    private int reasoningSequence;

    public synchronized void accept(AssistantReplyEvent event) {
        if ("message.reasoning.delta".equals(event.type())) {
            appendReasoning(event.content());
            return;
        }
        if (event.knowledge() != null) {
            updateKnowledge(event.knowledge());
            return;
        }
        if ("citation".equals(event.type()) && event.citation() != null) {
            appendCitation(event.citation());
            return;
        }
        if (event.tool() != null) {
            updateTool(event.tool());
        }
    }

    public synchronized List<ThinkingStepDetails> steps() {
        return List.copyOf(steps);
    }

    private void appendReasoning(String delta) {
        if (delta == null || delta.isEmpty()) {
            return;
        }
        if (!steps.isEmpty()) {
            ThinkingStepDetails last = steps.getLast();
            if ("REASONING".equals(last.type())) {
                steps.set(steps.size() - 1, new ThinkingStepDetails(
                        last.id(),
                        last.type(),
                        "SUCCESS",
                        last.title(),
                        last.content() + delta,
                        null,
                        null,
                        List.of()
                ));
                return;
            }
        }
        steps.add(new ThinkingStepDetails(
                "reasoning-" + ++reasoningSequence,
                "REASONING",
                "SUCCESS",
                "模型思考",
                delta,
                null,
                null,
                List.of()
        ));
    }

    private void updateKnowledge(KnowledgeTraceDetails knowledge) {
        int index = findStep("KNOWLEDGE", knowledge.id());
        ThinkingStepDetails step = new ThinkingStepDetails(
                knowledge.id(),
                "KNOWLEDGE",
                knowledge.status(),
                "查询知识库",
                null,
                null,
                knowledge,
                index < 0 ? List.of() : steps.get(index).citations()
        );
        if (index < 0) {
            steps.add(step);
        }
        else {
            steps.set(index, step);
        }
    }

    private void appendCitation(com.example.lesson01.knowledge.KnowledgeSearchResult citation) {
        for (int index = steps.size() - 1; index >= 0; index--) {
            ThinkingStepDetails step = steps.get(index);
            if (!"KNOWLEDGE".equals(step.type())) {
                continue;
            }
            List<com.example.lesson01.knowledge.KnowledgeSearchResult> citations = new ArrayList<>(
                    step.citations()
            );
            if (citations.stream().noneMatch(item -> item.chunkId() == citation.chunkId())) {
                citations.add(citation);
            }
            steps.set(index, new ThinkingStepDetails(
                    step.id(), step.type(), step.status(), step.title(), step.content(),
                    null, step.knowledge(), List.copyOf(citations)
            ));
            return;
        }
    }

    private void updateTool(ToolExecutionDetails tool) {
        String id = "tool-" + tool.id();
        int index = findStep("TOOL", id);
        ThinkingStepDetails step = new ThinkingStepDetails(
                id,
                "TOOL",
                tool.status(),
                tool.name(),
                null,
                tool,
                null,
                List.of()
        );
        if (index < 0) {
            steps.add(step);
        }
        else {
            steps.set(index, step);
        }
    }

    private int findStep(String type, String id) {
        for (int index = 0; index < steps.size(); index++) {
            ThinkingStepDetails step = steps.get(index);
            if (type.equals(step.type()) && id.equals(step.id())) {
                return index;
            }
        }
        return -1;
    }
}
