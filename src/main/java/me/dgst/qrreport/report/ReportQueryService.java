package me.dgst.qrreport.report;

import java.time.LocalDate;
import java.util.ArrayList;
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
import me.dgst.qrreport.search.SearchHighlighter;
import me.dgst.qrreport.search.SearchMatchKind;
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
            return hydrate(
                    reportSearchService.searchHits(search.q(), organizationId, true, pageable(search)),
                    pageable(search),
                    organizationId,
                    true,
                    search.q());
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
            return hydrate(
                    reportSearchService.searchHits(search.q(), null, false, pageable(search)),
                    pageable(search),
                    null,
                    false,
                    search.q());
        }
        return reportRepository.searchForAdmin(
                        escapeLike(search.reportNumber()),
                        escapeLike(search.productName()),
                        escapeLike(search.testName()),
                        pageable(search))
                .map(ReportView::from);
    }

    private Page<ReportView> hydrate(
            ReportSearchHits hits,
            Pageable pageable,
            UUID organizationId,
            boolean activeOnly,
            String query) {
        List<UUID> ids = hits.reports().stream().map(IndexedReport::id).toList();
        Map<UUID, Report> loaded = reportRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Report::getId, report -> report));
        List<ReportView> views = ids.stream()
                .map(loaded::get)
                .filter(Objects::nonNull)
                .filter(report -> report.getDeletedAt() == null)
                .filter(report -> !activeOnly || report.getStatus() == Report.Status.ACTIVE)
                .filter(report -> organizationId == null || organizationId.equals(report.getOrganization().getId()))
                .map(report -> ReportView.from(report, query))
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
        String testInstitution,
        String testPeriod,
        String subjectCount,
        String safetyResult,
        String efficacyData,
        List<EfficacyMetric> efficacyMetrics,
        Report.Status status,
        boolean publicPdfEnabled,
        String reportNumberHtml,
        String organizationNameHtml,
        String productNameHtml,
        String testNameHtml,
        List<String> matchedKinds) {

    ReportView {
        efficacyMetrics = efficacyMetrics == null ? List.of() : List.copyOf(efficacyMetrics);
        matchedKinds = matchedKinds == null ? List.of() : List.copyOf(matchedKinds);
    }

    static ReportView from(Report report) {
        return from(report, null);
    }

    static ReportView from(Report report, String query) {
        boolean highlight = query != null && !query.isBlank();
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
                report.getTestInstitution(),
                report.getTestPeriod(),
                report.getSubjectCount(),
                report.getSafetyResult(),
                report.getEfficacyData(),
                EfficacyMetric.parse(report.getEfficacyData()),
                report.getStatus(),
                report.isPublicPdfEnabled(),
                highlight ? SearchHighlighter.highlight(report.getReportNumber(), query) : null,
                highlight ? SearchHighlighter.highlight(report.getOrganization().getName(), query) : null,
                highlight ? SearchHighlighter.highlight(report.getProductName(), query) : null,
                highlight ? SearchHighlighter.highlight(report.getTestName(), query) : null,
                highlight ? matchedKinds(report, query) : List.of());
    }

    private static List<String> matchedKinds(Report report, String query) {
        List<String> kinds = new ArrayList<>();
        if (SearchHighlighter.matches(report.getReportNumber(), query)) {
            kinds.add(SearchMatchKind.REPORT.label());
        }
        if (SearchHighlighter.matches(report.getProductName(), query)) {
            kinds.add(SearchMatchKind.PRODUCT.label());
        }
        if (SearchHighlighter.matches(report.getOrganization().getName(), query)) {
            kinds.add(SearchMatchKind.ORGANIZATION.label());
        }
        if (SearchHighlighter.matches(report.getTestName(), query)) {
            kinds.add(SearchMatchKind.TEST.label());
        }
        return kinds;
    }
}
