package com.example.lesson01.auth;

import com.example.lesson01.agent.history.ChatHistoryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.auth.enabled=true",
        "spring.datasource.url=jdbc:h2:mem:security_integration;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "app.auth.bootstrap-admin.username=security-admin",
        "app.auth.bootstrap-admin.password=security-admin-password",
        "app.auth.bootstrap-admin.display-name=安全测试管理员",
        "app.auth.bootstrap-user.username=security-user",
        "app.auth.bootstrap-user.password=security-user-password",
        "app.auth.bootstrap-user.display-name=安全测试用户"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SecurityIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private ChatHistoryService chatHistoryService;

    @Test
    @Order(1)
    void shouldRequireAuthenticationAndExposeCsrfToken() throws Exception {
        mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andExpect(jsonPath("$.data.headerName").value("X-XSRF-TOKEN"))
                .andExpect(jsonPath("$.data.token").isNotEmpty());

        mockMvc.perform(get("/api/agents"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("请先登录"));
    }

    @Test
    @Order(2)
    void shouldAuthenticateAndEnforceReadOnlyUserRole() throws Exception {
        MockHttpSession userSession = login("security-user", "security-user-password");

        mockMvc.perform(get("/api/auth/me").session(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("security-user"))
                .andExpect(jsonPath("$.data.role").value("USER"));

        mockMvc.perform(get("/api/agents").session(userSession))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/evaluations/runs")
                        .session(userSession)
                        .param("agentId", "1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("当前账号没有执行此操作的权限"));

        mockMvc.perform(post("/api/agents")
                        .session(userSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("当前账号没有执行此操作的权限"));

        mockMvc.perform(post("/api/agents/messages/cancel")
                        .session(userSession)
                        .with(csrf())
                        .param("agentId", "1")
                        .param("sessionId", "missing-session")
                        .param("taskId", "missing-task"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(false));
    }

    @Test
    @Order(3)
    void shouldIsolateConversationsByAuthenticatedUser() throws Exception {
        AppUser admin = userRepository.findByUsername("security-admin").orElseThrow();
        String sessionId = "security-user-isolation-session";
        chatHistoryService.startTurn(admin.id(), 1L, sessionId, "security-user-isolation-task", "仅管理员可见");

        MockHttpSession adminSession = login("security-admin", "security-admin-password");
        MockHttpSession userSession = login("security-user", "security-user-password");

        mockMvc.perform(get("/api/agents/sessions")
                        .session(adminSession)
                        .param("agentId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].sessionId").value(sessionId));

        mockMvc.perform(get("/api/agents/sessions/messages")
                        .session(userSession)
                        .param("agentId", "1")
                        .param("sessionId", sessionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());

        mockMvc.perform(delete("/api/agents/sessions")
                        .session(userSession)
                        .with(csrf())
                        .param("agentId", "1")
                        .param("sessionId", sessionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("会话不存在或已删除"));

        assertThat(chatHistoryService.getMessages(admin.id(), 1L, sessionId)).hasSize(1);
    }

    @Test
    @Order(4)
    void shouldRejectBadPasswordAndInvalidateSessionOnLogout() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"security-user","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("用户名或密码错误"));

        MockHttpSession session = login("security-user", "security-user-password");
        mockMvc.perform(post("/api/auth/logout")
                        .session(session)
                        .with(csrf()))
                .andExpect(status().isOk());

        assertThat(session.isInvalid()).isTrue();
    }

    private MockHttpSession login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s"}
                                """.formatted(username, password)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(username))
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
