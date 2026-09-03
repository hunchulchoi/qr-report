package me.dgst.qrreport.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.mock.web.MockHttpSession;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class SecurityIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("qr_report_security_test")
            .withUsername("qr_report_security_test")
            .withPassword("qr_report_security_test");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearUsers() {
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM organizations");
    }

    @Test
    void anonymousUserIsRedirectedToLoginForAdmin() throws Exception {
        mockMvc.perform(get("/admin"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void qrRouteRequiresAuthenticationBeforeCheckingTheToken() throws Exception {
        mockMvc.perform(get("/q/sample"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void faviconIsPubliclyAvailableWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/favicon.svg"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("image/svg+xml"));
    }

    @Test
    void clientIsForbiddenFromAdminRoute() throws Exception {
        mockMvc.perform(get("/admin").with(user("client").roles("CLIENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanOpenAdminRoute() throws Exception {
        mockMvc.perform(get("/admin").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("대시보드")));
    }

    @Test
    void authenticatedClientCanOpenClientRoute() throws Exception {
        UUID organizationId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO organizations (id, name) VALUES (?, 'Security test organization')", organizationId);
        mockMvc.perform(get("/client").with(user(new AppUserPrincipal(
                        UUID.randomUUID(), organizationId, "client@example.com", UserRole.CLIENT))))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("대시보드")));
    }

    @Test
    void administratorCannotOpenClientRoute() throws Exception {
        mockMvc.perform(get("/client").with(user(new AppUserPrincipal(
                        UUID.randomUUID(), null, "admin@example.com", UserRole.ADMIN))))
                .andExpect(status().isForbidden());
    }

    @Test
    void validDatabaseUserLogsInAndRotatesTheSessionId() throws Exception {
        insertUser("admin@example.com", "correct-password", "ADMIN", "ACTIVE");
        var unauthenticatedSession = new MockHttpSession();
        var sessionIdBeforeLogin = unauthenticatedSession.getId();

        MvcResult result = mockMvc.perform(post("/login")
                        .with(csrf())
                        .session(unauthenticatedSession)
                        .param("email", "admin@example.com")
                        .param("password", "correct-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin"))
                .andReturn();

        var authenticatedSession = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(authenticatedSession).isNotNull();
        assertThat(authenticatedSession.getId()).isNotEqualTo(sessionIdBeforeLogin);
        mockMvc.perform(get("/admin").session(authenticatedSession))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("대시보드")));
    }

    @Test
    void clientDatabaseUserIsRedirectedToClientRouteAfterLogin() throws Exception {
        insertUser("client@example.com", "correct-password", "CLIENT", "ACTIVE");

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "client@example.com")
                        .param("password", "correct-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/client"));
    }

    @Test
    void disabledUserCannotAuthenticate() throws Exception {
        insertUser("disabled@example.com", "correct-password", "CLIENT", "DISABLED");

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "disabled@example.com")
                        .param("password", "correct-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void loginFailureMessageIsGeneric() throws Exception {
        mockMvc.perform(get("/login").param("error", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("이메일 또는 비밀번호가 올바르지 않습니다.")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("unknown@example.com"))));
    }

    @Test
    void loginPageDoesNotLoadDriverTour() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("tour-guide"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("driver.js"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("initPageTour"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("guide-help-btn"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("데모 페이지"))));
    }

    @Test
    void loginPageSendsStrictTransportSecurity() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(header().string("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains"));
    }

    private void insertUser(String email, String password, String role, String status) {
        UUID organizationId = null;
        if ("CLIENT".equals(role)) {
            organizationId = UUID.randomUUID();
            jdbcTemplate.update("INSERT INTO organizations (id, name) VALUES (?, ?)", organizationId, "Test organization");
        }
        jdbcTemplate.update("""
                        INSERT INTO users (id, organization_id, email, password_hash, display_name, role, status)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """,
                UUID.randomUUID(),
                organizationId,
                email,
                new BCryptPasswordEncoder().encode(password),
                "Test user",
                role,
                status);
    }

}
