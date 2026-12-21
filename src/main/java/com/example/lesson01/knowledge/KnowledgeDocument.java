package com.example.lesson01.knowledge;

import java.nio.file.Path;

record KnowledgeDocument(
        long id,
        long knowledgeBaseId,
        String fileName,
        String contentType,
        Path storagePath,
        String status
) {
}
