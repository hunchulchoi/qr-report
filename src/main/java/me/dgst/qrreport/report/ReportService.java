package me.dgst.qrreport.report;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import me.dgst.qrreport.audit.AuditAction;
import me.dgst.qrreport.audit.AuditService;
import me.dgst.qrreport.organization.Organization;
import me.dgst.qrreport.organization.OrganizationRepository;
import me.dgst.qrreport.search.IndexedReport;
import me.dgst.qrreport.search.ReportSearchService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@Transactional
public class ReportService {

    private static final Logger log = LoggerFactory.getLogger(ReportService.class);

    private final ReportRepository reportRepository;
    private final OrganizationRepository organizationRepository;
    private final AuditService auditService;
    private final ReportSearchService reportSearchService;

    public ReportService(
            ReportRepository reportRepository,
            OrganizationRepository organizationRepository,
            AuditService auditService,
            ReportSearchService reportSearchService) {
        this.reportRepository = reportRepository;
        this.organizationRepository = organizationRepository;
        this.auditService = auditService;
        this.reportSearchService = reportSearchService;
    }

    public UUID create(CreateReportCommand command) {
        if (command.organizationId() == null) {
            throw new ReportValidationException("고객사를 선택해 주세요.");
        }
        validate(command.reportNumber(), command.productName(), command.testName(), command.status());
        if (reportRepository.existsByReportNumber(command.reportNumber())) {
            throw new DuplicateReportNumberException(command.reportNumber());
        }
        Organization organization = organizationRepository.findById(command.organizationId())
                .orElseThrow(() -> new ReportNotFoundException(command.organizationId()));
        Report saved = reportRepository.save(new Report(organization, command));
        recordAudit(AuditAction.REPORT_CREATED, saved.getId(),
                Map.of("reportNumber", command.reportNumber(), "organizationId", command.organizationId()));
        indexAfterCommit(saved);
        return saved.getId();
    }

    public void update(UUID reportId, UpdateReportCommand command) {
        validate(command.reportNumber(), command.productName(), command.testName(), command.status());
        Report report = reportRepository.findByIdAndDeletedAtIsNull(reportId)
                .orElseThrow(() -> new ReportNotFoundException(reportId));
        if (!report.getReportNumber().equals(command.reportNumber()) && reportRepository.existsByReportNumber(command.reportNumber())) {
            throw new DuplicateReportNumberException(command.reportNumber());
        }
        report.update(command);
        recordAudit(AuditAction.REPORT_UPDATED, reportId,
                Map.of("reportNumber", command.reportNumber(), "status", command.status()));
        indexAfterCommit(report);
    }

    private void validate(String reportNumber, String productName, String testName, Report.Status status) {
        requireText(reportNumber, "보고서 번호를 입력해 주세요.");
        requireText(productName, "제품명을 입력해 주세요.");
        requireText(testName, "시험명을 입력해 주세요.");
        if (status == null) {
            throw new ReportValidationException("보고서 상태를 선택해 주세요.");
        }
    }

    private void indexAfterCommit(Report report) {
        IndexedReport snapshot = IndexedReport.from(report);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    reportSearchService.index(snapshot);
                }
            });
        } else {
            reportSearchService.index(snapshot);
        }
    }

    private void recordAudit(AuditAction action, UUID reportId, Map<String, ?> details) {
        try {
            auditService.record(action, "REPORT", reportId, details);
        } catch (RuntimeException exception) {
            log.warn("Audit logging failed for report {}", reportId, exception);
        }
    }

    private void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ReportValidationException(message);
        }
    }
}

record CreateReportCommand(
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

    CreateReportCommand(
            UUID organizationId,
            String reportNumber,
            String productName,
            String testName,
            LocalDate testDate,
            String resultSummary,
            Report.Status status,
            boolean publicPdfEnabled) {
        this(organizationId, reportNumber, productName, testName, testDate, resultSummary, null, null, null, null, null, status, publicPdfEnabled);
    }
}

record UpdateReportCommand(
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

    UpdateReportCommand(
            String reportNumber,
            String productName,
            String testName,
            LocalDate testDate,
            String resultSummary,
            Report.Status status,
            boolean publicPdfEnabled) {
        this(reportNumber, productName, testName, testDate, resultSummary, null, null, null, null, null, status, publicPdfEnabled);
    }
}

final class ReportNotFoundException extends IllegalArgumentException {

    ReportNotFoundException(UUID reportId) {
        super("Report not found: " + reportId);
    }
}

final class ReportValidationException extends IllegalArgumentException {

    ReportValidationException(String message) {
        super(message);
    }
}

final class DuplicateReportNumberException extends IllegalArgumentException {

    DuplicateReportNumberException(String reportNumber) {
        super("이미 사용 중인 보고서 번호입니다.");
    }
}
