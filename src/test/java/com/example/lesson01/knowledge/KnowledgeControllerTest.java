package com.example.lesson01.knowledge;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.apache.poi.xwpf.usermodel.XWPFDocument;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class KnowledgeControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private KnowledgeRepository knowledgeRepository;

    @Autowired
    private KnowledgeFileStorage knowledgeFileStorage;

    @Test
    void shouldListDefaultKnowledgeBase() throws Exception {
        mockMvc.perform(get("/api/knowledge-bases"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].slug").value("league-of-legends"))
                .andExpect(jsonPath("$.data[0].name").value("英雄联盟知识库"));
    }

    @Test
    void shouldCreateKnowledgeBase() throws Exception {
        mockMvc.perform(post("/api/knowledge-bases")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "英雄背景故事",
                                  "description": "英雄与地区背景资料"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.name").value("英雄背景故事"));
    }

    @Test
    void shouldReturnEmptySearchWhenRagIsDisabledInTests() throws Exception {
        mockMvc.perform(post("/api/knowledge-bases/search").param("knowledgeBaseId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "query": "纳什男爵有什么作用？"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void shouldRejectBlankSearchQuery() throws Exception {
        mockMvc.perform(post("/api/knowledge-bases/search").param("knowledgeBaseId", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "query": " "
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("检索问题不能为空"));
    }

    @Test
    void shouldPreviewRegisteredMarkdownDocumentInline() throws Exception {
        Path file = Files.createTempFile("knowledge-preview-", ".md");
        Files.writeString(file, "# 预览测试\n\n纳什男爵可以强化附近的小兵。");
        long documentId = knowledgeRepository.insertDocument(
                1,
                "preview.md",
                "text/markdown",
                file,
                UUID.randomUUID().toString(),
                Files.size(file)
        );

        try {
            mockMvc.perform(get("/api/knowledge-bases/documents/content")
                            .param("knowledgeBaseId", "1")
                            .param("documentId", String.valueOf(documentId)))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Disposition", containsString("inline")))
                    .andExpect(content().contentTypeCompatibleWith(new MediaType("text", "markdown")))
                    .andExpect(content().string(containsString("纳什男爵可以强化附近的小兵")));
        }
        finally {
            knowledgeRepository.deleteDocumentRows(documentId);
            Files.deleteIfExists(file);
        }
    }

    @Test
    void shouldAcceptAndExtractDocxPreviewText() throws Exception {
        byte[] docx;
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            document.createParagraph().createRun().setText("DOCX 术语预览：Gank 表示抓人。");
            document.write(output);
            docx = output.toByteArray();
        }

        MockMultipartFile upload = new MockMultipartFile(
                "file",
                "术语知识库.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                docx
        );
        KnowledgeFileStorage.UploadCandidate candidate = knowledgeFileStorage.inspect(upload);
        assertThat(candidate.extension()).isEqualTo("docx");

        Path file = knowledgeFileStorage.store(1, upload, candidate);
        long documentId = knowledgeRepository.insertDocument(
                1,
                candidate.fileName(),
                candidate.contentType(),
                file,
                candidate.checksum(),
                candidate.sizeBytes()
        );
        try {
            mockMvc.perform(get("/api/knowledge-bases/documents/preview-text")
                            .param("knowledgeBaseId", "1")
                            .param("documentId", String.valueOf(documentId)))
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
                    .andExpect(content().string(containsString("Gank 表示抓人")));
        }
        finally {
            knowledgeRepository.deleteDocumentRows(documentId);
            knowledgeFileStorage.delete(file);
        }
    }
}
