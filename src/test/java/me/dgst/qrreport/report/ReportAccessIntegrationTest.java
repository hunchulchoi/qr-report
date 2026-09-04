package me.dgst.qrreport.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import java.time.LocalDate;
import java.util.UUID;

import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.auth.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class ReportAccessIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("qr_report_report_test")
            .withUsername("qr_report_report_test")
            .withPassword("qr_report_report_test");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ReportService reportService;

    private UUID organizationA;
    private UUID organizationB;
    private UUID reportA;
    private UUID reportB;
    private AppUserPrincipal administrator;

    @BeforeEach
    void setUpReports() {
        jdbcTemplate.update("DELETE FROM report_files");
        jdbcTemplate.update("DELETE FROM qr_downloads");
        jdbcTemplate.update("DELETE FROM qr_codes");
        jdbcTemplate.update("DELETE FROM reports");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM organizations");

        organizationA = createOrganization("Organization A");
        organizationB = createOrganization("Organization B");
        UUID adminId = insertUser(null, "admin@example.com", "ADMIN");
        administrator = new AppUserPrincipal(adminId, null, "admin@example.com", UserRole.ADMIN);
        reportA = insertReport(organizationA, "A-100", "A product", "A test", "ACTIVE", null);
        reportB = insertReport(organizationB, "B-200", "B product", "B test", "ACTIVE", null);
    }

    @Test
    void clientSearchUsesTheAuthenticatedOrganizationInsteadOfAnOrganizationRequestParameter() throws Exception {
        mockMvc.perform(get("/client/reports")
                        .with(user(clientFor(organizationA)))
                        .param("organizationId", organizationB.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("A-100")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("B-200"))));
    }

    @Test
    void clientCannotOpenAnotherOrganizationsReportByDirectUuid() throws Exception {
        mockMvc.perform(get("/client/reports/{reportId}", reportB).with(user(clientFor(organizationA))))
                .andExpect(status().isNotFound());
    }

    @Test
    void clientCanOpenItsOwnReportByDirectUuid() throws Exception {
        UUID issuerId = insertUser(organizationA, "issuer@example.com", "CLIENT");
        insertActiveFile(reportA);
        insertActiveQr(reportA, issuerId);
        mockMvc.perform(get("/client/reports/{reportId}", reportA).with(user(clientFor(organizationA))))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("A-100")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/reports/" + reportA + "/file")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/reports/" + reportA + "/qr.png")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/reports/" + reportA + "/qr.svg")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<caption")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("본문으로 바로가기")));
    }

    @Test
    void clientDetailHidesDownloadActionsWithoutAnActiveFileOrQrCode() throws Exception {
        mockMvc.perform(get("/client/reports/{reportId}", reportA).with(user(clientFor(organizationA))))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("원본 PDF 다운로드"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("QR PNG 다운로드"))));
    }

    @Test
    void clientSearchExcludesInactiveAndSoftDeletedReportsAndTreatsWildcardsAsLiteralText() throws Exception {
        insertReport(organizationA, "A-300", "inactive product", "inactive test", "INACTIVE", null);
        insertReport(organizationA, "A-400", "deleted product", "deleted test", "ACTIVE", LocalDate.now());
        insertReport(organizationA, "A%500", "literal percent product", "literal percent test", "ACTIVE", null);

        mockMvc.perform(get("/client/reports")
                        .with(user(clientFor(organizationA)))
                        .param("reportNumber", "%"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("A%500")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("A-100"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("A-300"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("A-400"))));
    }

    @Test
    void updateRejectsASoftDeletedReport() {
        UUID deletedReportId = insertReport(organizationA, "A-400", "deleted product", "deleted test", "ACTIVE", LocalDate.now());

        assertThatThrownBy(() -> reportService.update(deletedReportId,
                new UpdateReportCommand("A-400", "updated product", "deleted test", null, null, Report.Status.ACTIVE, false)))
                .isInstanceOf(ReportNotFoundException.class);
    }

    @Test
    void duplicateReportNumberFailsWithoutCreatingAnotherReport() throws Exception {
        mockMvc.perform(post("/admin/reports")
                        .with(user(administrator))
                        .with(csrf())
                        .param("organizationId", organizationB.toString())
                        .param("reportNumber", "A-100")
                        .param("productName", "Duplicate product")
                        .param("testName", "Duplicate test"))
                .andExpect(status().isBadRequest())
                .andExpect(model().attribute("reportNumberError", "이미 사용 중인 보고서 번호입니다."))
                .andExpect(model().attributeDoesNotExist("error"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("이미 사용 중인 보고서 번호입니다.")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-invalid=\"true\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"report-number-error\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(
                        "Enter complete report information with a unique report number."))));

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM reports WHERE report_number = ?", Integer.class, "A-100"))
                .isEqualTo(1);
    }

    @Test
    void adminCanRegisterAReport() throws Exception {
        mockMvc.perform(post("/admin/reports")
                        .with(user(administrator))
                        .with(csrf())
                        .param("organizationId", organizationA.toString())
                        .param("reportNumber", "A-101")
                        .param("productName", "Registered product")
                        .param("testName", "Registered test"))
                .andExpect(status().is3xxRedirection());

        UUID createdId = jdbcTemplate.queryForObject(
                "SELECT id FROM reports WHERE report_number = ?", UUID.class, "A-101");
        mockMvc.perform(get("/admin/reports/{id}", createdId).with(user(administrator)))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"tab-btn-report-management\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"tab-btn-qr-management\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"qr-preview-dialog\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-haspopup=\"dialog\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("QR 발급 이력")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("QR PNG 다운로드")));

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM reports WHERE report_number = ?", Integer.class, "A-101"))
                .isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM qr_codes WHERE report_id = ?", Integer.class, createdId))
                .isEqualTo(1);
    }

    @Test
    void adminQrManagementShowsTokensAndAllSectionsWithoutNestedTabs() throws Exception {
        UUID issuerId = insertUser(null, "issuer@example.com", "ADMIN");
        String token = "TokenA1234";
        jdbcTemplate.update("""
                INSERT INTO qr_codes (id, report_id, public_token, status, issued_by)
                VALUES (?, ?, ?, 'ACTIVE', ?)
                """, UUID.randomUUID(), reportA, token, issuerId);
        jdbcTemplate.update("""
                INSERT INTO audit_logs (id, action, target_type, target_id, change_summary, ip_address)
                VALUES (?, 'REPORT_VIEWED', 'REPORT', ?, 'source=QR', '203.0.113.10')
                """, UUID.randomUUID(), reportA);

        String html = mockMvc.perform(get("/admin/reports/{id}", reportA).with(user(administrator)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("QR 토큰")))
                .andExpect(content().string(containsString("고정 QR 발급")))
                .andExpect(content().string(containsString("QR 발급 이력")))
                .andExpect(content().string(containsString("보고서 열람 이력")))
                .andExpect(content().string(not(containsString("id=\"tab-btn-qr\""))))
                .andExpect(content().string(not(containsString("id=\"tab-btn-history\""))))
                .andExpect(content().string(not(containsString("id=\"tab-btn-views\""))))
                .andReturn().getResponse().getContentAsString();

        assertThat(html)
                .contains("<p class=\"qr-token-row\"><span>QR 토큰</span> <code class=\"mono\">" + token + "</code></p>")
                .contains("<td data-label=\"QR 토큰\"><code class=\"mono\">" + token + "</code></td>");
    }

    @Test
    void adminQrManagementKeepsTheHistoryHeadingWhenNoQrHasBeenIssued() throws Exception {
        mockMvc.perform(get("/admin/reports/{id}", reportA).with(user(administrator)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"qr-history-title\"")))
                .andExpect(content().string(containsString("QR 발급 이력")))
                .andExpect(content().string(containsString("아직 발급된 QR 코드가 없습니다.")));
    }

    private UUID createOrganization(String name) {
        UUID organizationId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO organizations (id, name) VALUES (?, ?)", organizationId, name);
        return organizationId;
    }

    private UUID insertReport(
            UUID organizationId,
            String reportNumber,
            String productName,
            String testName,
            String status,
            LocalDate deletedAt) {
        UUID reportId = UUID.randomUUID();
        jdbcTemplate.update("""
                        INSERT INTO reports (id, organization_id, report_number, product_name, test_name, status, deleted_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """,
                reportId, organizationId, reportNumber, productName, testName, status, deletedAt);
        return reportId;
    }

    private AppUserPrincipal clientFor(UUID organizationId) {
        return new AppUserPrincipal(UUID.randomUUID(), organizationId, "client@example.com", UserRole.CLIENT);
    }

    private UUID insertUser(UUID organizationId, String email, String role) {
        UUID userId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO users (id, organization_id, email, password_hash, display_name, role, status)
                VALUES (?, ?, ?, 'hash', 'User', ?, 'ACTIVE')
                """, userId, organizationId, email, role);
        return userId;
    }

    private void insertActiveFile(UUID reportId) {
        jdbcTemplate.update("""
                INSERT INTO report_files (id, report_id, object_key, original_filename, content_type, size_bytes, version, status)
                VALUES (?, ?, ?, 'report.pdf', 'application/pdf', 12, 1, 'ACTIVE')
                """, UUID.randomUUID(), reportId, "reports/" + UUID.randomUUID() + ".pdf");
    }

    private void insertActiveQr(UUID reportId, UUID issuerId) {
        jdbcTemplate.update("""
                INSERT INTO qr_codes (id, report_id, public_token, status, issued_by)
                VALUES (?, ?, ?, 'ACTIVE', ?)
                """, UUID.randomUUID(), reportId, UUID.randomUUID().toString().replace("-", "").substring(0, 10), issuerId);
    }
}
