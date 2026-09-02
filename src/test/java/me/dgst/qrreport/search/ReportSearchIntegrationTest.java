package me.dgst.qrreport.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.auth.UserRole;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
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
class ReportSearchIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("qr_report_search_test")
            .withUsername("qr_report_search_test")
            .withPassword("qr_report_search_test");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ReportSearchService reportSearchService;

    private UUID organizationA;
    private UUID organizationB;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM search_suggestion_cache");
        jdbcTemplate.update("DELETE FROM report_files");
        jdbcTemplate.update("DELETE FROM qr_downloads");
        jdbcTemplate.update("DELETE FROM qr_codes");
        jdbcTemplate.update("DELETE FROM reports");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM organizations");

        organizationA = insertOrganization("고객사 A");
        organizationB = insertOrganization("고객사 B");
        insertReport(organizationA, "R-KO-1", "피부자극시험", "보습력 평가");
        insertReport(organizationB, "R-KO-2", "피부장벽시험", "탄력 평가");
        reportSearchService.rebuild();
    }

    @Test
    void headerIncludesKoreanSearchBoxForSignedInUsers() throws Exception {
        mockMvc.perform(get("/admin/reports").with(user(admin())))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("id=\"global-search-q\"")))
                .andExpect(content().string(Matchers.containsString("data-suggest-url=\"/admin/search/suggest\"")));
    }

    @Test
    void adminKoreanQueryMatchesNoriTokens() throws Exception {
        mockMvc.perform(get("/admin/reports").with(user(admin())).param("q", "피부"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("R-KO-1")))
                .andExpect(content().string(Matchers.containsString("R-KO-2")))
                .andExpect(content().string(Matchers.containsString("<mark>")))
                .andExpect(content().string(Matchers.containsString("class=\"search-match-kind\"")));

        mockMvc.perform(get("/admin/reports").with(user(admin())).param("q", "자극"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("R-KO-1")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("R-KO-2"))));
    }

    @Test
    void clientKoreanSearchStaysInsideOrganization() throws Exception {
        mockMvc.perform(get("/client/reports").with(user(client(organizationA))).param("q", "피부"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("R-KO-1")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("R-KO-2"))));
    }

    @Test
    void suggestionCacheUsesUnloggedTableAndServesCachedPayload() throws Exception {
        String persistence = jdbcTemplate.queryForObject(
                "SELECT relpersistence FROM pg_class WHERE relname = 'search_suggestion_cache'",
                String.class);
        assertThat(persistence).isEqualTo("u");

        mockMvc.perform(get("/admin/search/suggest").with(user(admin())).param("q", "피"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string(Matchers.containsString("피부자극시험")))
                .andExpect(content().string(Matchers.containsString("\"kindLabel\":\"제품\"")))
                .andExpect(content().string(Matchers.containsString("<mark>")));

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM search_suggestion_cache", Integer.class))
                .isEqualTo(1);

        jdbcTemplate.update(
                "UPDATE search_suggestion_cache SET suggestions = CAST(? AS jsonb)",
                "[{\"kind\":\"PRODUCT\",\"text\":\"cached-hit\",\"highlightedHtml\":\"cached-hit\"}]");

        mockMvc.perform(get("/admin/search/suggest").with(user(admin())).param("q", "피"))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("cached-hit")))
                .andExpect(content().string(Matchers.not(Matchers.containsString("피부자극시험"))));
    }

    private UUID insertOrganization(String name) {
        UUID organizationId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO organizations (id, name) VALUES (?, ?)", organizationId, name);
        return organizationId;
    }

    private void insertReport(UUID organizationId, String reportNumber, String productName, String testName) {
        jdbcTemplate.update(
                """
                        INSERT INTO reports (id, organization_id, report_number, product_name, test_name, status)
                        VALUES (?, ?, ?, ?, ?, 'ACTIVE')
                        """,
                UUID.randomUUID(),
                organizationId,
                reportNumber,
                productName,
                testName);
    }

    private AppUserPrincipal admin() {
        return new AppUserPrincipal(UUID.randomUUID(), null, "admin@example.com", UserRole.ADMIN);
    }

    private AppUserPrincipal client(UUID organizationId) {
        return new AppUserPrincipal(UUID.randomUUID(), organizationId, "client@example.com", UserRole.CLIENT);
    }
}
