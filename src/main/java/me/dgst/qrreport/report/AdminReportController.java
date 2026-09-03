package me.dgst.qrreport.report;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.organization.OrganizationService;
import me.dgst.qrreport.qr.QrService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequestMapping("/admin/reports")
public class AdminReportController {

    private final ReportService reportService;
    private final ReportQueryService reportQueryService;
    private final OrganizationService organizationService;
    private final QrService qrService;
    private final JdbcTemplate jdbcTemplate;
    private final ReportViewLogService reportViewLogService;

    public AdminReportController(
            ReportService reportService,
            ReportQueryService reportQueryService,
            OrganizationService organizationService,
            QrService qrService,
            JdbcTemplate jdbcTemplate,
            ReportViewLogService reportViewLogService) {
        this.reportService = reportService;
        this.reportQueryService = reportQueryService;
        this.organizationService = organizationService;
        this.qrService = qrService;
        this.jdbcTemplate = jdbcTemplate;
        this.reportViewLogService = reportViewLogService;
    }

    @GetMapping
    String list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String reportNumber,
            @RequestParam(required = false) String productName,
            @RequestParam(required = false) String testName,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            Model model,
            HttpServletRequest request) {
        addListModel(q, reportNumber, productName, testName, page, size, model);
        return isHtmx(request) ? "admin/reports/list :: results" : "admin/reports/list";
    }

    @GetMapping("/new")
    String newForm(Model model) {
        model.addAttribute("organizations", organizationService.findAll());
        model.addAttribute("report", null);
        return "admin/reports/form";
    }

    @PostMapping
    String create(
            @RequestParam UUID organizationId,
            @RequestParam String reportNumber,
            @RequestParam String productName,
            @RequestParam String testName,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate testDate,
            @RequestParam(required = false) String resultSummary,
            @RequestParam(required = false) String testInstitution,
            @RequestParam(required = false) String testPeriod,
            @RequestParam(required = false) String subjectCount,
            @RequestParam(required = false) String safetyResult,
            @RequestParam(required = false) String efficacyData,
            @RequestParam(defaultValue = "ACTIVE") Report.Status status,
            @RequestParam(defaultValue = "false") boolean publicPdfEnabled,
            @AuthenticationPrincipal AppUserPrincipal principal,
            Model model,
            HttpServletResponse response) {
        try {
            UUID reportId = reportService.create(new CreateReportCommand(
                    organizationId, reportNumber, productName, testName, testDate, resultSummary,
                    testInstitution, testPeriod, subjectCount, safetyResult, efficacyData,
                    status, publicPdfEnabled));
            if (principal != null) {
                qrService.issue(reportId, principal);
            }
            return "redirect:/admin/reports/" + reportId;
        } catch (DuplicateReportNumberException exception) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            addCreateFormModel(model, organizationId, reportNumber, productName, testName, testDate, resultSummary,
                    testInstitution, testPeriod, subjectCount, safetyResult, efficacyData, status, publicPdfEnabled);
            model.addAttribute("reportNumberError", "이미 사용 중인 보고서 번호입니다.");
            return "admin/reports/form";
        } catch (ReportValidationException exception) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            addCreateFormModel(model, organizationId, reportNumber, productName, testName, testDate, resultSummary,
                    testInstitution, testPeriod, subjectCount, safetyResult, efficacyData, status, publicPdfEnabled);
            model.addAttribute("error", exception.getMessage());
            return "admin/reports/form";
        }
    }

    @GetMapping("/{reportId}")
    String form(
            @PathVariable UUID reportId,
            @AuthenticationPrincipal AppUserPrincipal principal,
            Model model) {
        ReportView report = reportQueryService.findForAdmin(reportId).orElseThrow(() -> new ReportNotFoundException(reportId));
        model.addAttribute("organizations", organizationService.findAll());
        model.addAttribute("report", report);
        model.addAttribute("hasActiveFile", hasActiveFile(reportId));
        model.addAttribute("publicQrUrl", qrService.findActivePublicUrl(reportId, principal).orElse(null));
        model.addAttribute("qrHistory", qrService.history(reportId, principal).orElse(null));
        addViewLogModel(reportId, model);
        return "admin/reports/form";
    }

    @PostMapping("/{reportId}")
    String update(
            @PathVariable UUID reportId,
            @RequestParam String reportNumber,
            @RequestParam String productName,
            @RequestParam String testName,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate testDate,
            @RequestParam(required = false) String resultSummary,
            @RequestParam(required = false) String testInstitution,
            @RequestParam(required = false) String testPeriod,
            @RequestParam(required = false) String subjectCount,
            @RequestParam(required = false) String safetyResult,
            @RequestParam(required = false) String efficacyData,
            @RequestParam(defaultValue = "ACTIVE") Report.Status status,
            @RequestParam(defaultValue = "false") boolean publicPdfEnabled,
            @AuthenticationPrincipal AppUserPrincipal principal,
            Model model,
            HttpServletResponse response) {
        try {
            reportService.update(reportId, new UpdateReportCommand(
                    reportNumber, productName, testName, testDate, resultSummary,
                    testInstitution, testPeriod, subjectCount, safetyResult, efficacyData,
                    status, publicPdfEnabled));
            return "redirect:/admin/reports/" + reportId;
        } catch (DuplicateReportNumberException exception) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            model.addAttribute("organizations", organizationService.findAll());
            model.addAttribute("report", reportQueryService.findForAdmin(reportId).orElseThrow(() -> new ReportNotFoundException(reportId)));
            model.addAttribute("submittedReportNumber", reportNumber);
            model.addAttribute("reportNumberError", "이미 사용 중인 보고서 번호입니다.");
            model.addAttribute("hasActiveFile", hasActiveFile(reportId));
            model.addAttribute("publicQrUrl", qrService.findActivePublicUrl(reportId, principal).orElse(null));
            model.addAttribute("qrHistory", qrService.history(reportId, principal).orElse(null));
            addViewLogModel(reportId, model);
            return "admin/reports/form";
        } catch (ReportValidationException exception) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            model.addAttribute("organizations", organizationService.findAll());
            model.addAttribute("report", reportQueryService.findForAdmin(reportId).orElseThrow(() -> new ReportNotFoundException(reportId)));
            model.addAttribute("error", exception.getMessage());
            model.addAttribute("hasActiveFile", hasActiveFile(reportId));
            model.addAttribute("publicQrUrl", qrService.findActivePublicUrl(reportId, principal).orElse(null));
            model.addAttribute("qrHistory", qrService.history(reportId, principal).orElse(null));
            addViewLogModel(reportId, model);
            return "admin/reports/form";
        }
    }

    @ExceptionHandler(ReportNotFoundException.class)
    ResponseEntity<Void> reportNotFound() {
        return ResponseEntity.notFound().build();
    }

    private void addListModel(
            String q,
            String reportNumber,
            String productName,
            String testName,
            Integer page,
            Integer size,
            Model model) {
        ReportSearch search = new ReportSearch(q, reportNumber, productName, testName, page, size);
        var reports = reportQueryService.searchForAdmin(search);
        model.addAttribute("reports", reports);
        model.addAttribute("viewCounts", reportViewLogService.countsFor(
                reports.getContent().stream().map(ReportView::id).toList()));
        model.addAttribute("search", search);
    }

    private void addCreateFormModel(
            Model model,
            UUID organizationId,
            String reportNumber,
            String productName,
            String testName,
            LocalDate testDate,
            String resultSummary,
            String testInstitution,
            String testPeriod,
            String subjectCount,
            String safetyResult,
            String efficacyData,
            Report.Status status,
            boolean publicPdfEnabled) {
        model.addAttribute("organizations", organizationService.findAll());
        model.addAttribute("report", null);
        model.addAttribute("submittedOrganizationId", organizationId);
        model.addAttribute("submittedReportNumber", reportNumber);
        model.addAttribute("submittedProductName", productName);
        model.addAttribute("submittedTestName", testName);
        model.addAttribute("submittedTestDate", testDate);
        model.addAttribute("submittedResultSummary", resultSummary);
        model.addAttribute("submittedTestInstitution", testInstitution);
        model.addAttribute("submittedTestPeriod", testPeriod);
        model.addAttribute("submittedSubjectCount", subjectCount);
        model.addAttribute("submittedSafetyResult", safetyResult);
        model.addAttribute("submittedEfficacyData", efficacyData);
        model.addAttribute("submittedStatus", status);
        model.addAttribute("submittedPublicPdfEnabled", publicPdfEnabled);
    }

    private boolean isHtmx(HttpServletRequest request) {
        return "true".equals(request.getHeader("HX-Request"));
    }

    private boolean hasActiveFile(UUID reportId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT exists (SELECT 1 FROM report_files WHERE report_id = ? AND status = 'ACTIVE')",
                Boolean.class,
                reportId));
    }

    private void addViewLogModel(UUID reportId, Model model) {
        var history = reportViewLogService.history(reportId);
        model.addAttribute("viewHistory", history);
        model.addAttribute("viewCount", reportViewLogService.count(reportId));
    }
}
