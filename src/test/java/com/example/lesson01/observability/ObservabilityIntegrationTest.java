package com.example.lesson01.observability;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.ai.provider=stub",
        "app.knowledge.enabled=false",
        "EMBEDDING_API_KEY=observability-test-key",
        "management.prometheus.metrics.export.enabled=true",
        "management.endpoints.web.exposure.include=health,info,metrics,prometheus",
        "management.endpoint.health.probes.enabled=true",
        "management.endpoint.health.probes.add-additional-paths=true",
        "management.endpoint.health.group.liveness.include=livenessState,ping",
        "management.endpoint.health.group.readiness.include=readinessState,db,aiProvider,knowledge,mcpConfiguration"
})
@AutoConfigureMockMvc
class ObservabilityIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldPropagateOrGenerateRequestId() throws Exception {
        mockMvc.perform(get("/api/agents").header(RequestIdFilter.HEADER_NAME, "request-test-123"))
                .andExpect(status().isOk())
                .andExpect(header().string(RequestIdFilter.HEADER_NAME, "request-test-123"));

        mockMvc.perform(get("/api/agents").header(RequestIdFilter.HEADER_NAME, "invalid request id"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        RequestIdFilter.HEADER_NAME,
                        matchesPattern("[a-f0-9]{32}")
                ));
    }

    @Test
    void shouldExposeHealthProbesAndPrometheusMetrics() throws Exception {
        mockMvc.perform(get("/livez"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/readyz"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("http_server_requests_seconds")))
                .andExpect(content().string(containsString("app_knowledge_jobs")));
    }
}
