package com.example.lesson01.agent;

import com.example.lesson01.agent.tool.ToolExecutionDetails;
import com.example.lesson01.knowledge.KnowledgeSearchResult;

import java.util.List;

public record ThinkingStepDetails(
        String id,
        String type,
        String status,
        String title,
        String content,
        ToolExecutionDetails tool,
        KnowledgeTraceDetails knowledge,
        List<KnowledgeSearchResult> citations
) {
}
