package me.dgst.qrreport.report;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ReportQueryService {

    private final ReportRepository reportRepository;

    public ReportQueryService(ReportRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    public Optional<ReportView> findForClient(UUID reportId, UUID organizationId) {
        return reportRepository.findByIdAndOrganizationIdAndStatusAndDeletedAtIsNull(
                        reportId, organizationId, Report.Status.ACTIVE)
                .map(ReportView::from);
    }

    public Optional<ReportView> findForAdmin(UUID reportId) {
        return reportRepository.findByIdAndDeletedAtIsNull(reportId).map(ReportView::from);
    }

    public Page<ReportView> searchForClient(UUID organizationId, ReportSearch search) {
        return reportRepository.searchActiveForOrganization(
                        organizationId,
                        escapeLike(search.reportNumber()),
                        escapeLike(search.productName()),
                        escapeLike(search.testName()),
                        pageable(search))
                .map(ReportView::from);
    }

    public Page<ReportView> searchForAdmin(ReportSearch search) {
        return reportRepository.searchForAdmin(
                        escapeLike(search.reportNumber()),
                        escapeLike(search.productName()),
                        escapeLike(search.testName()),
                        pageable(search))
                .map(ReportView::from);
    }

    private PageRequest pageable(ReportSearch search) {
        return PageRequest.of(search.page(), search.size(), Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    private String escapeLike(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return value.toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}

record ReportSearch(String reportNumber, String productName, String testName, Integer page, Integer size) {

    ReportSearch {
        page = page == null || page < 0 ? 0 : page;
        size = size == null || size < 1 ? 20 : Math.min(size, 100);
    }
}

record ReportView(
        UUID id,
        UUID organizationId,
        String organizationName,
        boolean organizationHasLogo,
        String reportNumber,
        String productName,
        String testName,
        LocalDate testDate,
        String resultSummary,
        Report.Status status,
        boolean publicPdfEnabled) {

    static ReportView from(Report report) {
        return new ReportView(
                report.getId(),
                report.getOrganization().getId(),
                report.getOrganization().getName(),
                report.getOrganization().hasLogo(),
                report.getReportNumber(),
                report.getProductName(),
                report.getTestName(),
                report.getTestDate(),
                report.getResultSummary(),
                report.getStatus(),
                report.isPublicPdfEnabled());
    }
}
