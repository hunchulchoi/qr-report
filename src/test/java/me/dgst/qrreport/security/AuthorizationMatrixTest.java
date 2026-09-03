package me.dgst.qrreport.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.InputStream;
import java.net.URI;
import java.time.LocalDate;
import java.util.UUID;

import me.dgst.qrreport.audit.AuditService;
import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.auth.UserRole;
import me.dgst.qrreport.storage.ObjectStorage;
import me.dgst.qrreport.storage.StoredObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@Import(AuthorizationMatrixTest.FakeStorageConfiguration.class)
class AuthorizationMatrixTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("qr_report_authorization_matrix_test")
            .withUsername("qr_report_authorization_matrix_test")
            .withPassword("qr_report_authorization_matrix_test");

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockBean private AuditService auditService;

    private UUID organizationA;
    private UUID organizationB;
    private UUID reportA;
    private UUID reportB;
    private UUID reportWithoutQr;
    private AppUserPrincipal admin;
    private AppUserPrincipal clientA;
    private AppUserPrincipal clientB;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM audit_logs");
        jdbcTemplate.update("DELETE FROM qr_downloads");
        jdbcTemplate.update("DELETE FROM qr_codes");
        jdbcTemplate.update("DELETE FROM report_files");
        jdbcTemplate.update("DELETE FROM reports");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM organizations");

        organizationA = insertOrganization("Organization A", "ACTIVE");
        organizationB = insertOrganization("Organization B", "ACTIVE");
        reportA = insertReport(organizationA, "A-100", true);
        reportB = insertReport(organizationB, "B-200", false);
        reportWithoutQr = insertReport(organizationA, "A-300", false);
        admin = insertUser(null, "admin@example.com", "ADMIN", "ACTIVE", "correct-password");
        clientA = insertUser(organizationA, "client-a@example.com", "CLIENT", "ACTIVE", "correct-password");
        clientB = insertUser(organizationB, "client-b@example.com", "CLIENT", "ACTIVE", "correct-password");
        insertActivePdf(reportA, "reports/a.pdf");
        insertActivePdf(reportB, "reports/b.pdf");
        insertQr(reportA, "active-token-a", "ACTIVE", admin.userId());
        insertQr(reportB, "active-token-b", "ACTIVE", admin.userId());
        insertQr(reportWithoutQr, "inactive-token", "INACTIVE", admin.userId());
    }

    @Test
    void enforcesRoleTenantAndPublicTokenPoliciesAcrossEveryReportSurface() throws Exception {
        mockMvc.perform(get("/admin/reports"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
        mockMvc.perform(get("/client/reports"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/reports/{reportId}/file", reportA))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/reports/{reportId}/qr.png", reportA))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/q/active-token-a"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/q/active-token-a/file"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/q/inactive-token"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/q/inactive-token/file"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/admin/reports").with(user(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/client/reports").with(user(admin)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reports/{reportId}/file", reportA).with(user(admin)))
                .andExpect(status().isFound());
        mockMvc.perform(get("/reports/{reportId}/qr.png", reportA).with(user(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/reports/{reportId}/file", reportB).with(user(admin)))
                .andExpect(status().isFound());
        mockMvc.perform(get("/reports/{reportId}/qr.svg", reportB).with(user(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/q/active-token-a").with(user(admin)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/reports").with(user(clientA)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/client/reports").with(user(clientA)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("A-100")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("B-200"))));
        mockMvc.perform(get("/client/reports/{reportId}", reportA).with(user(clientA)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/client/reports/{reportId}", reportB).with(user(clientA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/reports/{reportId}/file", reportA).with(user(clientA)))
                .andExpect(status().isFound());
        mockMvc.perform(get("/reports/{reportId}/file", reportB).with(user(clientA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/reports/{reportId}/qr.svg", reportA).with(user(clientA)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/reports/{reportId}/qr.svg", reportB).with(user(clientA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/q/active-token-a").with(user(clientA)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("A-100")));
        mockMvc.perform(get("/q/active-token-a/file").with(user(clientA)))
                .andExpect(status().isFound());
        mockMvc.perform(get("/q/active-token-b").with(user(clientA)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/reports").with(user(clientB)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/client/reports").with(user(clientB)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("B-200")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("A-100"))));
        mockMvc.perform(get("/client/reports/{reportId}", reportB).with(user(clientB)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/client/reports/{reportId}", reportA).with(user(clientB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/reports/{reportId}/file", reportB).with(user(clientB)))
                .andExpect(status().isFound());
        mockMvc.perform(get("/reports/{reportId}/file", reportA).with(user(clientB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/reports/{reportId}/qr.png", reportB).with(user(clientB)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/reports/{reportId}/qr.png", reportA).with(user(clientB)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/admin/reports/{reportId}/qr", reportWithoutQr).with(user(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/reports/" + reportWithoutQr));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM qr_codes WHERE report_id = ? AND status = 'ACTIVE'", Integer.class, reportWithoutQr))
                .isEqualTo(1);
        mockMvc.perform(get("/admin/reports/{reportId}", reportWithoutQr).with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("QR PNG 다운로드")));
    }

    @Test
    void rejectsDisabledAndInactiveOrganizationLoginsAndBlocksAnExistingClientSession() throws Exception {
        UUID inactiveOrganization = insertOrganization("Inactive organization", "INACTIVE");
        insertUser(inactiveOrganization, "inactive-org@example.com", "CLIENT", "ACTIVE", "correct-password");
        insertUser(organizationA, "disabled@example.com", "CLIENT", "DISABLED", "correct-password");

        mockMvc.perform(post("/login").with(csrf())
                        .param("email", "inactive-org@example.com")
                        .param("password", "correct-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));
        mockMvc.perform(post("/login").with(csrf())
                        .param("email", "disabled@example.com")
                        .param("password", "correct-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));

        MvcResult login = mockMvc.perform(post("/login").with(csrf())
                        .session(new MockHttpSession())
                        .param("email", clientA.email())
                        .param("password", "correct-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/client"))
                .andReturn();
        MockHttpSession clientSession = (MockHttpSession) login.getRequest().getSession(false);
        jdbcTemplate.update("UPDATE organizations SET status = 'INACTIVE' WHERE id = ?", organizationA);

        mockMvc.perform(get("/client/reports").session(clientSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/q/active-token-a").session(clientSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/q/active-token-a/file").session(clientSession))
                .andExpect(status().isForbidden());
    }

    @Test
    void clientLoginAfterScanningQrReturnsToTheScannedReport() throws Exception {
        MvcResult scan = mockMvc.perform(get("/q/active-token-a"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"))
                .andReturn();
        MockHttpSession session = (MockHttpSession) scan.getRequest().getSession(false);

        mockMvc.perform(post("/login").with(csrf()).session(session)
                        .param("email", clientA.email())
                        .param("password", "correct-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("http://localhost/q/active-token-a"));
    }

    @Test
    void keepsTheBusinessResultWhenAuditPersistenceFailsAndRejectsUploadsOverThirtyMiB() throws Exception {
        doThrow(new RuntimeException("audit database unavailable"))
                .when(auditService).record(any(), any(), any(), any());
        doThrow(new RuntimeException("audit database unavailable"))
                .when(auditService).recordAs(any(), any(), any(), any(), any());

        mockMvc.perform(post("/admin/reports").with(user(admin)).with(csrf())
                        .param("organizationId", organizationA.toString())
                        .param("reportNumber", "AUDIT-RESILIENT")
                        .param("productName", "Audit product")
                        .param("testName", "Audit test"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/admin/reports/*"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM reports WHERE report_number = 'AUDIT-RESILIENT'", Integer.class)).isEqualTo(1);

        mockMvc.perform(get("/reports/{reportId}/file", reportA).with(user(admin)))
                .andExpect(status().isFound());

        byte[] tooLargePdf = new byte[(int) (30L * 1024 * 1024 + 1)];
        System.arraycopy("%PDF-".getBytes(), 0, tooLargePdf, 0, 5);
        mockMvc.perform(multipart("/admin/reports/{reportId}/file", reportA)
                        .file(new MockMultipartFile("file", "large.pdf", "application/pdf", tooLargePdf))
                        .with(user(admin)).with(csrf()))
                .andExpect(status().is3xxRedirection());
    }

    private UUID insertOrganization(String name, String status) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO organizations (id, name, status) VALUES (?, ?, ?)", id, name, status);
        return id;
    }

    private UUID insertReport(UUID organizationId, String reportNumber, boolean publicPdfEnabled) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                        INSERT INTO reports (id, organization_id, report_number, product_name, test_name, test_date, result_summary, status, public_pdf_enabled)
                        VALUES (?, ?, ?, 'Product', 'Safety test', ?, 'Public summary', 'ACTIVE', ?)
                        """,
                id, organizationId, reportNumber, LocalDate.of(2026, 8, 28), publicPdfEnabled);
        return id;
    }

    private AppUserPrincipal insertUser(UUID organizationId, String email, String role, String status, String password) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                        INSERT INTO users (id, organization_id, email, password_hash, display_name, role, status)
                        VALUES (?, ?, ?, ?, 'Test user', ?, ?)
                        """,
                id, organizationId, email, new BCryptPasswordEncoder().encode(password), role, status);
        return new AppUserPrincipal(id, organizationId, email, UserRole.valueOf(role));
    }

    private void insertActivePdf(UUID reportId, String key) {
        jdbcTemplate.update("""
                        INSERT INTO report_files (id, report_id, object_key, original_filename, content_type, size_bytes, version, status)
                        VALUES (?, ?, ?, 'report.pdf', 'application/pdf', 12, 1, 'ACTIVE')
                        """, UUID.randomUUID(), reportId, key);
    }

    private void insertQr(UUID reportId, String token, String status, UUID issuedBy) {
        jdbcTemplate.update("""
                        INSERT INTO qr_codes (id, report_id, public_token, status, issued_by)
                        VALUES (?, ?, ?, ?, ?)
                        """, UUID.randomUUID(), reportId, token, status, issuedBy);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeStorageConfiguration {
        @Bean
        @Primary
        ObjectStorage objectStorage() {
            return new ObjectStorage() {
                @Override public StoredObject put(String key, InputStream input, long size, String contentType) {
                    return new StoredObject(key, size, contentType);
                }

                @Override public URI presignGet(String key, java.time.Duration ttl) {
                    return URI.create("https://storage.example.test/" + key);
                }

                @Override public void delete(String key) {
                }
            };
        }
    }
}
