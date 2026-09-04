package me.dgst.qrreport.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.InputStream;
import java.net.URI;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.auth.UserRole;
import me.dgst.qrreport.organization.OrganizationService;
import me.dgst.qrreport.qr.QrService;
import me.dgst.qrreport.report.Report;
import me.dgst.qrreport.report.ReportFileService;
import me.dgst.qrreport.storage.ObjectStorage;
import me.dgst.qrreport.storage.StoredObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@Import(AuditIntegrationTest.FakeStorageConfiguration.class)
class AuditIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("qr_report_audit_test")
            .withUsername("qr_report_audit_test")
            .withPassword("qr_report_audit_test");

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AuditService auditService;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private ReportFileService reportFileService;
    @Autowired private QrService qrService;
    @Autowired private OrganizationService organizationService;
    @Autowired private MockMvc mockMvc;

    private UUID organizationId;
    private AppUserPrincipal administrator;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM audit_logs");
        jdbcTemplate.update("DELETE FROM qr_downloads");
        jdbcTemplate.update("DELETE FROM qr_codes");
        jdbcTemplate.update("DELETE FROM report_files");
        jdbcTemplate.update("DELETE FROM reports");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM organizations");
        organizationId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO organizations (id, name) VALUES (?, '감사 고객사')", organizationId);
        UUID actorId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO users (id, email, password_hash, display_name, role, status)
                VALUES (?, 'auditor@example.com', 'hash', '감사 관리자', 'ADMIN', 'ACTIVE')
                """, actorId);
        administrator = new AppUserPrincipal(actorId, null, "auditor@example.com", UserRole.ADMIN);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(administrator, "N/A", administrator.getAuthorities()));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.42");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void clearRequestContext() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void recordsBusinessEventsWithActorTargetIpTimestampAndSanitizedSummary() throws Exception {
        mockMvc.perform(post("/admin/reports")
                        .with(user(administrator)).with(csrf()).with(this::withAuditIp)
                        .param("organizationId", organizationId.toString())
                        .param("reportNumber", "AUDIT-100")
                        .param("productName", "임상 앰플")
                        .param("testName", "피부 안전성")
                        .param("resultSummary", "TOP SECRET file body"))
                .andExpect(status().is3xxRedirection());
        UUID reportId = jdbcTemplate.queryForObject(
                "SELECT id FROM reports WHERE report_number = 'AUDIT-100'", UUID.class);
        mockMvc.perform(post("/admin/reports/{reportId}", reportId)
                        .with(user(administrator)).with(csrf()).with(this::withAuditIp)
                        .param("reportNumber", "AUDIT-100")
                        .param("productName", "개선 앰플")
                        .param("testName", "피부 안전성")
                        .param("resultSummary", "password=do-not-store"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(multipart("/admin/reports/{reportId}/file", reportId)
                        .file(new MockMultipartFile("file", "confidential.pdf", "application/pdf",
                                "%PDF-1.7\nTOP SECRET file body".getBytes()))
                        .with(user(administrator)).with(csrf()).with(this::withAuditIp))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/reports/{reportId}/file", reportId)
                        .with(user(administrator)).with(this::withAuditIp))
                .andExpect(status().isFound());
        qrService.issue(reportId, administrator);
        qrService.download(reportId, administrator, "PNG");
        organizationService.deactivate(organizationId, administrator.userId());
        transactionTemplate.executeWithoutResult(status -> { });

        var events = jdbcTemplate.query("""
                        SELECT action, actor_id, target_id, ip_address, created_at, change_summary
                        FROM audit_logs ORDER BY created_at, action
                        """,
                (rs, rowNum) -> new AuditRow(
                        rs.getString("action"),
                        rs.getObject("actor_id", UUID.class),
                        rs.getObject("target_id", UUID.class),
                        rs.getString("ip_address"),
                        rs.getObject("created_at", java.time.OffsetDateTime.class).toInstant(),
                        rs.getString("change_summary")));

        assertThat(events).extracting(AuditRow::action).contains(
                "REPORT_CREATED", "REPORT_UPDATED", "FILE_UPLOADED", "FILE_DOWNLOADED",
                "QR_ISSUED", "QR_DOWNLOADED", "ORGANIZATION_DEACTIVATED");
        assertThat(events).allSatisfy(event -> {
            assertThat(event.actorId()).isEqualTo(administrator.userId());
            assertThat(event.targetId()).isNotNull();
            assertThat(event.ipAddress()).isEqualTo("203.0.113.42");
            assertThat(event.createdAt()).isNotNull();
            assertThat(event.summary()).doesNotContainIgnoringCase("password")
                    .doesNotContain("TOP SECRET file body")
                    .doesNotContain("confidential.pdf");
        });
    }

    @Test
    void recordsTheContainerResolvedAddressInsteadOfTrustingAForwardedHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.5");
        request.addHeader("X-Forwarded-For", "198.51.100.73, 10.0.0.5");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        auditService.record(AuditAction.REPORT_UPDATED, "REPORT", UUID.randomUUID(), Map.of("status", "ACTIVE"));

        assertThat(jdbcTemplate.queryForObject("SELECT ip_address FROM audit_logs", String.class))
                .isEqualTo("10.0.0.5");
    }

    private MockHttpServletRequest withAuditIp(MockHttpServletRequest request) {
        request.setRemoteAddr("203.0.113.42");
        return request;
    }

    record AuditRow(String action, UUID actorId, UUID targetId, String ipAddress, java.time.Instant createdAt, String summary) { }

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
                @Override public void delete(String key) { }
            };
        }
    }
}
