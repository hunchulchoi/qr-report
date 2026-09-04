package me.dgst.qrreport.qr;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import me.dgst.qrreport.audit.AuditAction;
import me.dgst.qrreport.audit.AuditService;
import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.auth.UserRole;
import me.dgst.qrreport.report.EfficacyMetric;
import me.dgst.qrreport.report.Report;
import me.dgst.qrreport.report.ReportRepository;
import me.dgst.qrreport.storage.ObjectStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class QrService {

    private static final Logger log = LoggerFactory.getLogger(QrService.class);

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String PUBLIC_TOKEN_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final int PUBLIC_TOKEN_LENGTH = 10;
    private static final Duration PUBLIC_PDF_TTL = Duration.ofMinutes(5);

    private final ReportRepository reportRepository;
    private final QrCodeRepository qrCodeRepository;
    private final ObjectStorage objectStorage;
    private final JdbcTemplate jdbcTemplate;
    private final AuditService auditService;
    private final String publicBaseUrl;

    public QrService(
            ReportRepository reportRepository,
            QrCodeRepository qrCodeRepository,
            ObjectStorage objectStorage,
            JdbcTemplate jdbcTemplate,
            AuditService auditService,
            @Value("${PUBLIC_BASE_URL:https://qr-report.devfor.link}") String publicBaseUrl) {
        this.reportRepository = reportRepository;
        this.qrCodeRepository = qrCodeRepository;
        this.objectStorage = objectStorage;
        this.jdbcTemplate = jdbcTemplate;
        this.auditService = auditService;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
    }

    public QrView issue(UUID reportId, AppUserPrincipal actor) {
        Report report = findAuthorizedReport(reportId, actor);
        QrCode qrCode = qrCodeRepository.findByReportId(reportId).orElse(null);
        if (qrCode == null) {
            qrCode = qrCodeRepository.save(new QrCode(report, newPublicToken(), actor.userId()));
            recordAudit(actor, AuditAction.QR_ISSUED, reportId, Map.of("state", "issued"));
        } else if (qrCode.getStatus() == QrCode.Status.INACTIVE) {
            qrCode.activate();
            recordAudit(actor, AuditAction.QR_ISSUED, reportId, Map.of("state", "reissued"));
        }
        return view(qrCode);
    }

    public void deactivate(UUID reportId, AppUserPrincipal actor) {
        QrCode qrCode = qrCodeRepository.findByReportId(reportId)
                .orElseThrow(() -> new QrNotFoundException(reportId));
        findAuthorizedReport(reportId, actor);
        qrCode.deactivate();
        recordAudit(actor, AuditAction.QR_DEACTIVATED, reportId, Map.of("state", "deactivated"));
    }

    public QrView download(UUID reportId, AppUserPrincipal actor, String format) {
        findAuthorizedReport(reportId, actor);
        QrCode qrCode = qrCodeRepository.findByReportId(reportId)
                .filter(code -> code.getStatus() == QrCode.Status.ACTIVE)
                .orElseThrow(() -> new QrNotFoundException(reportId));
        jdbcTemplate.update("INSERT INTO qr_downloads (id, qr_code_id, downloaded_by, format) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), qrCode.getId(), actor.userId(), format);
        recordAudit(actor, AuditAction.QR_DOWNLOADED, reportId, Map.of("format", format));
        return view(qrCode);
    }

    @Transactional(readOnly = true)
    public Optional<QrHistory> history(UUID reportId, AppUserPrincipal actor) {
        findAuthorizedReport(reportId, actor);
        return qrCodeRepository.findByReportId(reportId).map(qrCode -> {
            String issuerEmail = jdbcTemplate.query("""
                            SELECT email FROM users WHERE id = ?
                            """,
                    (resultSet, rowNum) -> resultSet.getString("email"), qrCode.issuedBy()).stream().findFirst().orElse(null);
            List<QrDownloadRow> downloads = jdbcTemplate.query("""
                            SELECT download.downloaded_at, download.format, downloader.email
                            FROM qr_downloads download
                            LEFT JOIN users downloader ON downloader.id = download.downloaded_by
                            WHERE download.qr_code_id = ?
                            ORDER BY download.downloaded_at DESC
                            """,
                    (resultSet, rowNum) -> new QrDownloadRow(
                            resultSet.getObject("downloaded_at", java.time.OffsetDateTime.class).toInstant(),
                            resultSet.getString("format"),
                            resultSet.getString("email")),
                    qrCode.getId());
            return new QrHistory(qrCode.issuedAt(), issuerEmail, qrCode.getPublicToken(), qrCode.getStatus().name(), downloads);
        });
    }

    @Transactional(readOnly = true)
    public Optional<String> findActivePublicUrl(UUID reportId, AppUserPrincipal actor) {
        findAuthorizedReport(reportId, actor);
        return qrCodeRepository.findByReportId(reportId)
                .filter(code -> code.getStatus() == QrCode.Status.ACTIVE)
                .map(this::view)
                .map(QrView::publicUrl);
    }

    public PublicBridgeView findBridge(String publicToken) {
        QrCode qrCode = requireActivePublicQr(publicToken);
        Report report = qrCode.getReport();
        return new PublicBridgeView(
                report.getProductName(),
                report.getOrganization().getName(),
                view(qrCode).publicUrl(),
                "/q/" + qrCode.getPublicToken() + "/view");
    }

    public PublicReportView findForClient(String publicToken, AppUserPrincipal actor) {
        QrCode qrCode = requireActivePublicQr(publicToken);
        Report report = qrCode.getReport();
        boolean hasPublicPdf = report.isPublicPdfEnabled() && activeObjectKey(report.getId()).isPresent();
        PublicReportView view = new PublicReportView(
                report.getTestName(), report.getReportNumber(), report.getProductName(), report.getTestDate(), report.getResultSummary(),
                report.getTestInstitution(), report.getTestPeriod(), report.getSubjectCount(), report.getSafetyResult(), report.getEfficacyData(),
                EfficacyMetric.parse(report.getEfficacyData()),
                report.getOrganization().getName(),
                report.getOrganization().hasLogo() ? "/organization-logos/" + report.getOrganization().getId() : null,
                hasPublicPdf ? publicPdfPath(qrCode.getPublicToken()) : null);
        auditService.recordAs(actor == null ? null : actor.userId(), AuditAction.REPORT_VIEWED, "REPORT", report.getId(), Map.of("source", "QR"));
        return view;
    }

    @Transactional(readOnly = true)
    public URI publicPdf(String publicToken, AppUserPrincipal actor) {
        QrCode qrCode = requireActivePublicQr(publicToken);
        Report report = qrCode.getReport();
        if (!report.isPublicPdfEnabled()) {
            throw new PublicQrUnavailableException(publicToken);
        }
        String objectKey = activeObjectKey(report.getId()).orElseThrow(() -> new PublicQrUnavailableException(publicToken));
        return objectStorage.presignGet(objectKey, PUBLIC_PDF_TTL);
    }

    private QrCode requireActivePublicQr(String publicToken) {
        QrCode qrCode = qrCodeRepository.findByPublicTokenAndStatus(publicToken, QrCode.Status.ACTIVE)
                .orElseThrow(() -> new PublicQrUnavailableException(publicToken));
        Report report = qrCode.getReport();
        if (report.getStatus() != Report.Status.ACTIVE || report.getDeletedAt() != null) {
            throw new PublicQrUnavailableException(publicToken);
        }
        return qrCode;
    }

    private java.util.Optional<String> activeObjectKey(UUID reportId) {
        return jdbcTemplate.query("""
                        SELECT object_key FROM report_files
                        WHERE report_id = ? AND status = 'ACTIVE'
                        ORDER BY version DESC LIMIT 1
                        """,
                (resultSet, rowNum) -> resultSet.getString("object_key"), reportId).stream().findFirst();
    }

    private void recordAudit(AppUserPrincipal actor, AuditAction action, UUID reportId, Map<String, ?> details) {
        try {
            auditService.recordAs(actor.userId(), action, "REPORT_QR", reportId, details);
        } catch (RuntimeException exception) {
            log.warn("Audit logging failed for QR action {} on {}", action, reportId, exception);
        }
    }

    private Report findAuthorizedReport(UUID reportId, AppUserPrincipal actor) {
        if (actor == null) {
            throw new QrNotFoundException(reportId);
        }
        Report report = reportRepository.findByIdAndDeletedAtIsNull(reportId)
                .orElseThrow(() -> new QrNotFoundException(reportId));
        if (actor.role() == UserRole.ADMIN) {
            return report;
        }
        if (actor.role() == UserRole.CLIENT
                && report.getStatus() == Report.Status.ACTIVE
                && report.getOrganization().getId().equals(actor.organizationId())) {
            return report;
        }
        throw new QrNotFoundException(reportId);
    }

    private QrView view(QrCode qrCode) {
        return new QrView(
                qrCode.getPublicToken(),
                publicBaseUrl + "/q/" + qrCode.getPublicToken(),
                qrCode.getReport().getProductName(),
                qrCode.getReport().getReportNumber());
    }

    private String publicPdfPath(String publicToken) {
        return "/q/" + publicToken + "/file";
    }

    private String newPublicToken() {
        StringBuilder token = new StringBuilder(PUBLIC_TOKEN_LENGTH);
        for (int index = 0; index < PUBLIC_TOKEN_LENGTH; index++) {
            token.append(PUBLIC_TOKEN_ALPHABET.charAt(RANDOM.nextInt(PUBLIC_TOKEN_ALPHABET.length())));
        }
        return token.toString();
    }

}

record QrView(String publicToken, String publicUrl, String productName, String reportNumber) {
}

record PublicBridgeView(String productName, String organizationName, String publicUrl, String continueUrl) {
}

record QrHistory(java.time.Instant issuedAt, String issuedByEmail, String publicToken, String status, java.util.List<QrDownloadRow> downloads) {
}

record QrDownloadRow(java.time.Instant downloadedAt, String format, String downloadedByEmail) {
}

record PublicReportView(
        String testName,
        String reportNumber,
        String productName,
        java.time.LocalDate testDate,
        String resultSummary,
        String testInstitution,
        String testPeriod,
        String subjectCount,
        String safetyResult,
        String efficacyData,
        java.util.List<me.dgst.qrreport.report.EfficacyMetric> efficacyMetrics,
        String organizationName,
        String organizationLogoUrl,
        String pdfUrl) {

    PublicReportView(
            String testName,
            String reportNumber,
            String productName,
            java.time.LocalDate testDate,
            String resultSummary,
            String organizationName,
            String organizationLogoUrl,
            String pdfUrl) {
        this(testName, reportNumber, productName, testDate, resultSummary, null, null, null, null, null, java.util.List.of(), organizationName, organizationLogoUrl, pdfUrl);
    }
}

final class QrNotFoundException extends IllegalArgumentException {
    QrNotFoundException(UUID reportId) {
        super("QR code not found: " + reportId);
    }
}

final class PublicQrUnavailableException extends IllegalArgumentException {
    PublicQrUnavailableException(String publicToken) {
        super("QR code is unavailable");
    }
}
