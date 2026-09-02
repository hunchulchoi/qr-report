package me.dgst.qrreport.report;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import me.dgst.qrreport.search.IndexedReport;
import me.dgst.qrreport.search.ReportSearchHits;
import me.dgst.qrreport.search.ReportSearchService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ReportQueryService {

    private final ReportRepository reportRepository;
    private final ReportSearchService reportSearchService;

    public ReportQueryService(ReportRepository reportRepository, ReportSearchService reportSearchService) {
        this.reportRepository = reportRepository;
        this.reportSearchService = reportSearchService;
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
        if (hasLuceneQuery(search)) {
            return hydrate(reportSearchService.searchHits(search.q(), organizationId, true, pageable(search)), pageable(search), organizationId, true);
        }
        return reportRepository.searchActiveForOrganization(
                        organizationId,
                        escapeLike(search.reportNumber()),
                        escapeLike(search.productName()),
                        escapeLike(search.testName()),
                        pageable(search))
                .map(ReportView::from);
    }

    public Page<ReportView> searchForAdmin(ReportSearch search) {
        if (hasLuceneQuery(search)) {
            return hydrate(reportSearchService.searchHits(search.q(), null, false, pageable(search)), pageable(search), null, false);
        }
        return reportRepository.searchForAdmin(
                        escapeLike(search.reportNumber()),
                        escapeLike(search.productName()),
                        escapeLike(search.testName()),
                        pageable(search))
                .map(ReportView::from);
    }

    private Page<ReportView> hydrate(ReportSearchHits hits, Pageable pageable, UUID organizationId, boolean activeOnly) {
        List<UUID> ids = hits.reports().stream().map(IndexedReport::id).toList();
        Map<UUID, Report> loaded = reportRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Report::getId, report -> report));
        List<ReportView> views = ids.stream()
                .map(loaded::get)
                .filter(Objects::nonNull)
                .filter(report -> report.getDeletedAt() == null)
                .filter(report -> !activeOnly || report.getStatus() == Report.Status.ACTIVE)
                .filter(report -> organizationId == null || organizationId.equals(report.getOrganization().getId()))
                .map(ReportView::from)
                .toList();
        return new PageImpl<>(views, pageable, hits.total());
    }

    private boolean hasLuceneQuery(ReportSearch search) {
        return search.q() != null && !search.q().isBlank();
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

record ReportSearch(String q, String reportNumber, String productName, String testName, Integer page, Integer size) {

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
