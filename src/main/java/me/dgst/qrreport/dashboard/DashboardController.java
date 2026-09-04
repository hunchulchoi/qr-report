package me.dgst.qrreport.dashboard;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import me.dgst.qrreport.auth.AppUserPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class DashboardController {

    private final JdbcTemplate jdbcTemplate;

    public DashboardController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/admin")
    String adminDashboard(Model model) {
        model.addAttribute("activeOrganizationCount", count("SELECT count(*) FROM organizations WHERE status = 'ACTIVE' AND deleted_at IS NULL"));
        model.addAttribute("activeReportCount", count("SELECT count(*) FROM reports WHERE status = 'ACTIVE' AND deleted_at IS NULL"));
        model.addAttribute("issuedQrCount", count("SELECT count(*) FROM qr_codes WHERE status = 'ACTIVE'"));
        model.addAttribute("auditCount", count("SELECT count(*) FROM audit_logs"));
        model.addAttribute("recentReports", recentReports(null));
        model.addAttribute("recentQrIssues", recentQrIssues());
        return "admin/dashboard";
    }

    @GetMapping("/client")
    String clientDashboard(@AuthenticationPrincipal AppUserPrincipal principal, Model model) {
        if (principal == null || principal.organizationId() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        UUID organizationId = principal.organizationId();
        model.addAttribute("assignedReportCount", count("SELECT count(*) FROM reports WHERE organization_id = ? AND deleted_at IS NULL", organizationId));
        model.addAttribute("issuedQrCount", count("""
                SELECT count(*) FROM qr_codes qr
                JOIN reports report ON report.id = qr.report_id
                WHERE report.organization_id = ? AND report.deleted_at IS NULL AND qr.status = 'ACTIVE'
                """, organizationId));
        model.addAttribute("downloadablePdfCount", count("""
                SELECT count(DISTINCT report.id) FROM reports report
                JOIN report_files file ON file.report_id = report.id AND file.status = 'ACTIVE'
                WHERE report.organization_id = ? AND report.status = 'ACTIVE' AND report.deleted_at IS NULL
                """, organizationId));
        model.addAttribute("recentReports", recentReports(organizationId));
        return "client/dashboard";
    }

    @GetMapping("/admin/wiki")
    String adminWiki() {
        return "admin/wiki/index";
    }

    @GetMapping("/admin/audit")
    String auditList(@RequestParam(defaultValue = "0") int page, Model model) {
        int safePage = Math.max(0, page);
        model.addAttribute("auditLogs", recentAuditLogs(50, safePage * 50));
        model.addAttribute("page", safePage);
        model.addAttribute("hasNext", count("SELECT count(*) FROM audit_logs") > (safePage + 1L) * 50L);
        return "admin/audit/list";
    }

    private long count(String sql, Object... arguments) {
        Long result = jdbcTemplate.queryForObject(sql, Long.class, arguments);
        return result == null ? 0 : result;
    }

    private List<RecentReport> recentReports(UUID organizationId) {
        String sql = organizationId == null
                ? """
                    SELECT report.id, report.report_number, report.product_name, report.test_name,
                           organization.id AS organization_id, organization.name,
                           organization.logo_thumbnail_object_key IS NOT NULL AS organization_has_logo, report.status
                    FROM reports report JOIN organizations organization ON organization.id = report.organization_id
                    WHERE report.deleted_at IS NULL ORDER BY report.created_at DESC LIMIT 5
                    """
                : """
                    SELECT report.id, report.report_number, report.product_name, report.test_name,
                           organization.id AS organization_id, organization.name,
                           organization.logo_thumbnail_object_key IS NOT NULL AS organization_has_logo, report.status
                    FROM reports report JOIN organizations organization ON organization.id = report.organization_id
                    WHERE report.organization_id = ? AND report.status = 'ACTIVE' AND report.deleted_at IS NULL
                    ORDER BY report.created_at DESC LIMIT 5
                    """;
        return organizationId == null ? jdbcTemplate.query(sql, this::mapRecentReport)
                : jdbcTemplate.query(sql, this::mapRecentReport, organizationId);
    }

    private List<RecentQrIssue> recentQrIssues() {
        return jdbcTemplate.query("""
                        SELECT report.id, report.report_number, report.product_name, qr.issued_at, issuer.email
                        FROM qr_codes qr
                        JOIN reports report ON report.id = qr.report_id
                        LEFT JOIN users issuer ON issuer.id = qr.issued_by
                        WHERE report.deleted_at IS NULL
                        ORDER BY qr.issued_at DESC LIMIT 5
                        """, this::mapRecentQrIssue);
    }

    private List<AuditRow> recentAuditLogs(int limit, int offset) {
        return jdbcTemplate.query("""
                        SELECT log.created_at, log.action, log.target_type, log.target_id, log.change_summary, log.ip_address,
                               user_account.email, user_account.role
                        FROM audit_logs log
                        LEFT JOIN users user_account ON user_account.id = log.actor_id
                        ORDER BY log.created_at DESC LIMIT ? OFFSET ?
                        """, this::mapAuditRow, limit, offset);
    }

    private RecentReport mapRecentReport(ResultSet resultSet, int rowNum) throws SQLException {
        return new RecentReport(
                resultSet.getObject("id", UUID.class), resultSet.getString("report_number"),
                resultSet.getString("product_name"), resultSet.getString("test_name"),
                resultSet.getObject("organization_id", UUID.class), resultSet.getString("name"),
                resultSet.getBoolean("organization_has_logo"), resultSet.getString("status"));
    }

    private RecentQrIssue mapRecentQrIssue(ResultSet resultSet, int rowNum) throws SQLException {
        return new RecentQrIssue(
                resultSet.getObject("id", UUID.class),
                resultSet.getString("report_number"),
                resultSet.getString("product_name"),
                resultSet.getObject("issued_at", java.time.OffsetDateTime.class).toInstant(),
                resultSet.getString("email"));
    }

    private AuditRow mapAuditRow(ResultSet resultSet, int rowNum) throws SQLException {
        return new AuditRow(
                resultSet.getObject("created_at", java.time.OffsetDateTime.class).toInstant(),
                resultSet.getString("action"), resultSet.getString("target_type"),
                resultSet.getObject("target_id", UUID.class), resultSet.getString("change_summary"),
                resultSet.getString("ip_address"), resultSet.getString("email"), resultSet.getString("role"));
    }

    public record RecentReport(UUID id, String reportNumber, String productName, String testName,
            UUID organizationId, String organizationName, boolean organizationHasLogo, String status) { }

    public record RecentQrIssue(UUID reportId, String reportNumber, String productName, Instant issuedAt, String issuerEmail) { }

    public record AuditRow(
            Instant createdAt, String action, String targetType, UUID targetId, String summary,
            String ipAddress, String actorEmail, String actorRole) { }
}
