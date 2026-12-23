package com.example.lesson01.agent.mcp;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "EMBEDDING_API_KEY=")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class McpServerControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldManageMcpServerLifecycle() throws Exception {
        mockMvc.perform(post("/api/mcp-servers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "key": "local-docs",
                                  "name": "本地文档服务",
                                  "endpoint": "http://localhost:9999/mcp",
                                  "transport": "STREAMABLE_HTTP",
                                  "authType": "NONE",
                                  "enabled": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.key").value("local-docs"))
                .andExpect(jsonPath("$.data.configured").value(true))
                .andExpect(jsonPath("$.data.agentCount").value(0));

        long serverId = findServerId("local-docs");

        mockMvc.perform(put("/api/mcp-servers").param("serverId", String.valueOf(serverId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "key": "local-docs",
                                  "name": "内部文档服务",
                                  "endpoint": "https://example.com/mcp",
                                  "transport": "STREAMABLE_HTTP",
                                  "authType": "BEARER",
                                  "enabled": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("内部文档服务"))
                .andExpect(jsonPath("$.data.authType").value("BEARER"))
                .andExpect(jsonPath("$.data.credentialRef").doesNotExist())
                .andExpect(jsonPath("$.data.configured").value(false));

        mockMvc.perform(patch("/api/mcp-servers/status").param("serverId", String.valueOf(serverId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "enabled": false }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        mockMvc.perform(post("/api/mcp-servers/tools/call").param("serverId", String.valueOf(serverId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "toolName": "search_docs",
                                  "arguments": { "query": "Spring AI" }
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("MCP 服务已停用，不能调用工具"));

        mockMvc.perform(delete("/api/mcp-servers").param("serverId", String.valueOf(serverId)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/mcp-servers").param("serverId", String.valueOf(serverId)))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldUseDefaultCredentialAndProtectBoundServer() throws Exception {
        mockMvc.perform(post("/api/mcp-servers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "key": "missing-credential",
                                  "name": "缺少凭证",
                                  "endpoint": "https://example.com/mcp",
                                  "transport": "STREAMABLE_HTTP",
                                  "authType": "BEARER",
                                  "enabled": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.authType").value("BEARER"))
                .andExpect(jsonPath("$.data.credentialRef").doesNotExist())
                .andExpect(jsonPath("$.data.configured").value(false));

        long webSearchId = findServerId("web-search");
        mockMvc.perform(delete("/api/mcp-servers").param("serverId", String.valueOf(webSearchId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("MCP 服务已绑定 Agent，请先解除绑定"));
    }

    private long findServerId(String key) throws Exception {
        String body = mockMvc.perform(get("/api/mcp-servers"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        var root = new com.fasterxml.jackson.databind.ObjectMapper().readTree(body);
        for (var server : root.path("data")) {
            if (key.equals(server.path("key").asText())) {
                return server.path("id").asLong();
            }
        }
        throw new AssertionError("MCP server not found: " + key);
    }
}
