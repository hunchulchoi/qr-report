package me.dgst.qrreport.report;

import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import me.dgst.qrreport.auth.AppUserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequestMapping("/client/reports")
public class ClientReportController {

    private final ReportQueryService reportQueryService;
    private final JdbcTemplate jdbcTemplate;

    public ClientReportController(ReportQueryService reportQueryService, JdbcTemplate jdbcTemplate) {
        this.reportQueryService = reportQueryService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping
    String list(
            @AuthenticationPrincipal AppUserPrincipal principal,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String reportNumber,
            @RequestParam(required = false) String productName,
            @RequestParam(required = false) String testName,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            Model model,
            HttpServletRequest request) {
        ReportSearch search = new ReportSearch(q, reportNumber, productName, testName, page, size);
        model.addAttribute("reports", reportQueryService.searchForClient(principal.organizationId(), search));
        model.addAttribute("search", search);
        return isHtmx(request) ? "client/reports/list :: results" : "client/reports/list";
    }

    @GetMapping("/{reportId}")
    String detail(@PathVariable UUID reportId, @AuthenticationPrincipal AppUserPrincipal principal, Model model) {
        ReportView report = reportQueryService.findForClient(reportId, principal.organizationId())
                .orElseThrow(() -> new ReportNotFoundException(reportId));
        model.addAttribute("report", report);
        model.addAttribute("hasActiveFile", exists("SELECT exists (SELECT 1 FROM report_files WHERE report_id = ? AND status = 'ACTIVE')", reportId));
        model.addAttribute("hasActiveQr", exists("SELECT exists (SELECT 1 FROM qr_codes WHERE report_id = ? AND status = 'ACTIVE')", reportId));
        return "client/reports/detail";
    }

    @ExceptionHandler(ReportNotFoundException.class)
    ResponseEntity<Void> reportNotFound() {
        return ResponseEntity.notFound().build();
    }

    private boolean isHtmx(HttpServletRequest request) {
        return "true".equals(request.getHeader("HX-Request"));
    }

    private boolean exists(String sql, UUID reportId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(sql, Boolean.class, reportId));
    }
}
