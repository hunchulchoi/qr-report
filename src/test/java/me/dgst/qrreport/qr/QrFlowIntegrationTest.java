package me.dgst.qrreport.qr;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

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
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = "PUBLIC_BASE_URL=https://qr-report.devfor.link")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@Import(QrFlowIntegrationTest.FakeStorageConfiguration.class)
class QrFlowIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("qr_report_qr_test")
            .withUsername("qr_report_qr_test")
            .withPassword("qr_report_qr_test");

    @Autowired
    private QrService qrService;

    @Autowired
    private QrImageRenderer qrImageRenderer;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RecordingObjectStorage objectStorage;

    private UUID organizationA;
    private UUID organizationB;
    private UUID reportA;
    private AppUserPrincipal admin;

    @BeforeEach
    void setUp() {
        objectStorage.reset();
        jdbcTemplate.update("DELETE FROM audit_logs");
        jdbcTemplate.update("DELETE FROM qr_downloads");
        jdbcTemplate.update("DELETE FROM qr_codes");
        jdbcTemplate.update("DELETE FROM report_files");
        jdbcTemplate.update("DELETE FROM reports");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM organizations");
        organizationA = insertOrganization("Safe Organization");
        organizationB = insertOrganization("Other Organization");
        reportA = insertReport(organizationA, "REPORT-100", false);
        admin = insertUser(null, "ADMIN");
    }

    @Test
    void issueIsIdempotentAndUsesAnOpaqueShortPublicToken() {
        var first = qrService.issue(reportA, admin);
        var second = qrService.issue(reportA, clientFor(organizationA));

        assertThat(first.publicToken()).isEqualTo(second.publicToken())
                .matches("[A-Za-z0-9]{10}");
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM qr_codes WHERE report_id = ?", Integer.class, reportA))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT action FROM audit_logs WHERE target_id = ?", String.class, reportA))
                .isEqualTo("QR_ISSUED");
    }

    @Test
    void rendersDownloadSafePngAndSvgQrImagesForAuthorizedTenant() throws Exception {
        qrService.issue(reportA, admin);

        assertThat(qrImageRenderer.png("https://qr-report.devfor.link/q/token", 256))
                .startsWith(new byte[] {(byte) 0x89, 'P', 'N', 'G'});
        assertThat(qrImageRenderer.svg("https://qr-report.devfor.link/q/token", 256))
                .startsWith("<?xml")
                .contains("<svg")
                .contains("viewBox=");

        var svg = mockMvc.perform(get("/reports/{reportId}/qr.svg", reportA).with(user(clientFor(organizationA))))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("image/svg+xml"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"report-qr.svg\""))
                .andReturn()
                .getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(svg)
                .contains("Safe product")
                .contains("REPORT-100")
                .contains("데모용입니다. 실제 데이터가 아닙니다")
                .doesNotContain("https://");

        mockMvc.perform(get("/reports/{reportId}/qr.png", reportA).with(user(clientFor(organizationA))))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"report-qr.png\""));

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM qr_downloads", Integer.class)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM audit_logs WHERE action = 'QR_DOWNLOADED'", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void clientCannotDownloadAnotherOrganizationsQr() throws Exception {
        qrService.issue(reportA, admin);

        mockMvc.perform(get("/reports/{reportId}/qr.png", reportA).with(user(clientFor(organizationB))))
                .andExpect(status().isNotFound());
    }

    @Test
    void qrBridgeIsPublicWithoutLoginAndShowsTitleOrgAndUrl() throws Exception {
        var qr = qrService.issue(reportA, admin);

        mockMvc.perform(get("/q/{token}", qr.publicToken()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("임상시험 보고서 페이지입니다")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("접속하시겠습니까")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Safe product")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Safe Organization")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(qr.publicUrl())))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/q/" + qr.publicToken() + "/view")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("데모 페이지입니다")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Public summary"))));
        mockMvc.perform(get("/q/{token}", qr.publicToken()).with(user(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/q/{token}", qr.publicToken()).with(user(clientFor(organizationB))))
                .andExpect(status().isOk());
    }

    @Test
    void qrBridgeDoesNotRecordReportViewed() throws Exception {
        var qr = qrService.issue(reportA, admin);

        mockMvc.perform(get("/q/{token}", qr.publicToken()))
                .andExpect(status().isOk());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM audit_logs WHERE action = 'REPORT_VIEWED'", Integer.class))
                .isZero();
    }

    @Test
    void anonymousQrViewIsLoggedWithIpAndWithoutAUser() throws Exception {
        var qr = qrService.issue(reportA, admin);

        mockMvc.perform(get("/q/{token}/view", qr.publicToken())
                        .with(request -> {
                            request.setRemoteAddr("198.51.100.25");
                            return request;
                        })
                        .header("X-Forwarded-For", "203.0.113.99"))
                .andExpect(status().isOk());

        var audit = jdbcTemplate.queryForMap("""
                SELECT actor_id, target_id, ip_address
                FROM audit_logs WHERE action = 'REPORT_VIEWED'
                """);
        assertThat(audit.get("actor_id")).isNull();
        assertThat(audit.get("target_id")).isEqualTo(reportA);
        assertThat(audit.get("ip_address")).isEqualTo("198.51.100.25");
    }

    @Test
    void successfulQrReportViewRecordsTheClientAndAppearsInAdminManagement() throws Exception {
        var qr = qrService.issue(reportA, admin);
        AppUserPrincipal viewer = clientFor(organizationA);

        mockMvc.perform(get("/q/{token}/view", qr.publicToken())
                        .with(user(viewer))
                        .with(request -> {
                            request.setRemoteAddr("198.51.100.24");
                            return request;
                        }))
                .andExpect(status().isOk());

        var audit = jdbcTemplate.queryForMap("""
                SELECT action, actor_id, target_id, ip_address
                FROM audit_logs WHERE action = 'REPORT_VIEWED'
                """);
        assertThat(audit.get("actor_id")).isEqualTo(viewer.userId());
        assertThat(audit.get("target_id")).isEqualTo(reportA);
        assertThat(audit.get("ip_address")).isEqualTo("198.51.100.24");

        mockMvc.perform(get("/admin/reports").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("열람 횟수")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data-label=\"열람 횟수\">1")));
        mockMvc.perform(get("/admin/reports/{reportId}", reportA).with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("열람 이력")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(viewer.email())))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("198.51.100.24")));
    }

    @Test
    void publicPageShowsOnlyApprovedFieldsAndHidesThePdfWhenDisabled() throws Exception {
        var qr = qrService.issue(reportA, admin);

        mockMvc.perform(get("/q/{token}/view", qr.publicToken()).with(user(clientFor(organizationA))))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Safety test")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("REPORT-100")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Safe product")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("2026-08-28")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Public summary")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Safe Organization")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("noindex,nofollow")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("signed-pdf"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(reportA.toString()))));
    }

    @Test
    void publicPageExposesOnlyAnActivePdfThroughASignedUrlWhenEnabled() throws Exception {
        UUID publicReport = insertReport(organizationA, "REPORT-200", true);
        insertActivePdf(publicReport, "reports/private-object.pdf");
        var qr = qrService.issue(publicReport, admin);

        AppUserPrincipal viewer = clientFor(organizationA);
        mockMvc.perform(get("/q/{token}/view", qr.publicToken()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/q/" + qr.publicToken() + "/file")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("private-object.pdf"))));
        mockMvc.perform(get("/q/{token}/file", qr.publicToken()))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://storage.example.test/signed-pdf"));
    }

    @Test
    void publicPdfRouteIsUnavailableWhenTheReportDoesNotEnablePublicPdf() throws Exception {
        var qr = qrService.issue(reportA, admin);

        mockMvc.perform(get("/q/{token}/file", qr.publicToken()).with(user(clientFor(organizationA))))
                .andExpect(status().isNotFound());
    }

    @Test
    void publicPdfRedirectPresignsOnlyTheActiveObjectForFiveMinutes() throws Exception {
        UUID publicReport = insertReport(organizationA, "REPORT-300", true);
        insertActivePdf(publicReport, "reports/public-object.pdf");
        var qr = qrService.issue(publicReport, admin);

        mockMvc.perform(get("/q/{token}/file", qr.publicToken()).with(user(clientFor(organizationA))))
                .andExpect(status().isFound());

        assertThat(objectStorage.presignRequests).containsExactly(
                new PresignRequest("reports/public-object.pdf", Duration.ofMinutes(5)));
    }

    @Test
    void inactiveQrShowsTheUnavailablePage() throws Exception {
        var qr = qrService.issue(reportA, admin);
        jdbcTemplate.update("UPDATE qr_codes SET status = 'INACTIVE' WHERE public_token = ?", qr.publicToken());

        mockMvc.perform(get("/q/{token}", qr.publicToken()).with(user(clientFor(organizationA))))
                .andExpect(status().isNotFound())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("이 QR 코드는 현재 확인할 수 없습니다")));
    }

    private UUID insertOrganization(String name) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO organizations (id, name) VALUES (?, ?)", id, name);
        return id;
    }

    private UUID insertReport(UUID organizationId, String reportNumber, boolean publicPdfEnabled) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                        INSERT INTO reports (id, organization_id, report_number, product_name, test_name, test_date, result_summary, status, public_pdf_enabled)
                        VALUES (?, ?, ?, 'Safe product', 'Safety test', ?, 'Public summary', 'ACTIVE', ?)
                        """,
                id, organizationId, reportNumber, LocalDate.of(2026, 8, 28), publicPdfEnabled);
        return id;
    }

    private void insertActivePdf(UUID reportId, String objectKey) {
        jdbcTemplate.update("""
                        INSERT INTO report_files (id, report_id, object_key, original_filename, content_type, size_bytes, version, status)
                        VALUES (?, ?, ?, 'report.pdf', 'application/pdf', 12, 1, 'ACTIVE')
                        """,
                UUID.randomUUID(), reportId, objectKey);
    }

    private AppUserPrincipal insertUser(UUID organizationId, String role) {
        UUID id = UUID.randomUUID();
        String email = role.toLowerCase() + id + "@example.com";
        jdbcTemplate.update("""
                        INSERT INTO users (id, organization_id, email, password_hash, display_name, role, status)
                        VALUES (?, ?, ?, 'hash', 'Test user', ?, 'ACTIVE')
                        """,
                id, organizationId, email, role);
        return new AppUserPrincipal(id, organizationId, email, UserRole.valueOf(role));
    }

    private AppUserPrincipal clientFor(UUID organizationId) {
        return insertUser(organizationId, "CLIENT");
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeStorageConfiguration {

        @Bean
        @Primary
        RecordingObjectStorage objectStorage() {
            return new RecordingObjectStorage();
        }
    }

    record PresignRequest(String key, Duration ttl) {
    }

    static class RecordingObjectStorage implements ObjectStorage {

        private final List<PresignRequest> presignRequests = new ArrayList<>();

        void reset() {
            presignRequests.clear();
        }

        @Override
        public StoredObject put(String key, InputStream input, long size, String contentType) {
            return new StoredObject(key, size, contentType);
        }

        @Override
        public URI presignGet(String key, Duration ttl) {
            presignRequests.add(new PresignRequest(key, ttl));
            return URI.create("https://storage.example.test/signed-pdf");
        }

        @Override
        public void delete(String key) {
        }
    }
}
