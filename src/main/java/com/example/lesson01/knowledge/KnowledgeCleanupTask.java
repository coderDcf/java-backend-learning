package com.example.lesson01.knowledge;

import java.util.List;

public record KnowledgeCleanupTask(
        long jobId,
        long documentId,
        List<String> vectorIds,
        int retryCount,
        String status
) {
}
