package me.dgst.qrreport.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class DashboardControllerTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("qr_report_dashboard_test")
            .withUsername("qr_report_dashboard_test")
            .withPassword("qr_report_dashboard_test");

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    private UUID organizationA;
    private UUID organizationB;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM audit_logs");
        jdbcTemplate.update("DELETE FROM qr_downloads");
        jdbcTemplate.update("DELETE FROM qr_codes");
        jdbcTemplate.update("DELETE FROM report_files");
        jdbcTemplate.update("DELETE FROM reports");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM organizations");
        organizationA = organization("고객사 A");
        organizationB = organization("고객사 B");
        report(organizationA, "A-100", "A 제품");
        report(organizationB, "B-200", "B 제품");
    }

    @Test
    void adminDashboardProvidesKpisRecentActivityAndAccessibleRoleAwareNavigation() throws Exception {
        mockMvc.perform(get("/admin").with(user(admin())))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("활성 고객사")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("활성 보고서")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("최근 QR 발급")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("최근 QR 발급 목록")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("발급 일시")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("발급자")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("감사 로그")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<html lang=\"ko\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<header")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<main")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<footer")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("데모 페이지입니다")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<caption")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("scope=\"col\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("고객사 관리")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("보고서 관리")));
    }

    @Test
    void dashboardUsesOneHtmlDocumentWithOneBodyAndLandmarks() throws Exception {
        MvcResult result = mockMvc.perform(get("/admin").with(user(admin())))
                .andExpect(status().isOk())
                .andReturn();

        String html = result.getResponse().getContentAsString();
        assertThat(occurrences(html, "<html")).isEqualTo(1);
        assertThat(occurrences(html, "<body")).isEqualTo(1);
        assertThat(occurrences(html, "<main")).isEqualTo(1);
    }

    @Test
    void clientDashboardDisplaysOnlyItsOrganizationReportsAndClientNavigation() throws Exception {
        mockMvc.perform(get("/client").with(user(client(organizationA))))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("A-100")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("B-200"))))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("내 보고서")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("고객사 관리"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("업무 WIKI"))))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"main-content\"")));
    }

    @Test
    void adminWikiProvidesReadOnlyOperationalGuides() throws Exception {
        mockMvc.perform(get("/admin/wiki").with(user(admin())))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("업무 WIKI")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("보고서 운영")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("신규 보고서 등록 절차")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("QR 발급 전 체크리스트")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("장애 발생 시 대응 절차")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("aria-current=\"page\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("문서 수정"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("문서 삭제"))));
    }

    @Test
    void adminWikiRejectsClientUsers() throws Exception {
        mockMvc.perform(get("/admin/wiki").with(user(client(organizationA))))
                .andExpect(status().isForbidden());
    }

    private UUID organization(String name) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO organizations (id, name) VALUES (?, ?)", id, name);
        return id;
    }

    private void report(UUID organizationId, String reportNumber, String productName) {
        jdbcTemplate.update("""
                INSERT INTO reports (id, organization_id, report_number, product_name, test_name, status)
                VALUES (?, ?, ?, ?, '피부 안전성', 'ACTIVE')
                """, UUID.randomUUID(), organizationId, reportNumber, productName);
    }

    private AppUserPrincipal admin() {
        return new AppUserPrincipal(UUID.randomUUID(), null, "admin@example.com", UserRole.ADMIN);
    }

    private AppUserPrincipal client(UUID organizationId) {
        return new AppUserPrincipal(UUID.randomUUID(), organizationId, "client@example.com", UserRole.CLIENT);
    }

    private int occurrences(String value, String fragment) {
        return value.split(java.util.regex.Pattern.quote(fragment), -1).length - 1;
    }
}
