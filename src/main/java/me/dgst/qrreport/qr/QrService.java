package me.dgst.qrreport.qr;

import java.net.URI;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import me.dgst.qrreport.audit.AuditAction;
import me.dgst.qrreport.audit.AuditService;
import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.auth.UserRole;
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
            auditService.recordAs(actor.userId(), AuditAction.QR_ISSUED, "REPORT_QR", reportId, Map.of("state", "issued"));
        } else if (qrCode.getStatus() == QrCode.Status.INACTIVE) {
            qrCode.activate();
            auditService.recordAs(actor.userId(), AuditAction.QR_ISSUED, "REPORT_QR", reportId, Map.of("state", "reissued"));
        }
        return view(qrCode);
    }

    public void deactivate(UUID reportId, AppUserPrincipal actor) {
        QrCode qrCode = qrCodeRepository.findByReportId(reportId)
                .orElseThrow(() -> new QrNotFoundException(reportId));
        findAuthorizedReport(reportId, actor);
        qrCode.deactivate();
        auditService.recordAs(actor.userId(), AuditAction.QR_DEACTIVATED, "REPORT_QR", reportId, Map.of("state", "deactivated"));
    }

    public QrView download(UUID reportId, AppUserPrincipal actor, String format) {
        findAuthorizedReport(reportId, actor);
        QrCode qrCode = qrCodeRepository.findByReportId(reportId)
                .filter(code -> code.getStatus() == QrCode.Status.ACTIVE)
                .orElseThrow(() -> new QrNotFoundException(reportId));
        jdbcTemplate.update("INSERT INTO qr_downloads (id, qr_code_id, downloaded_by, format) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), qrCode.getId(), actor.userId(), format);
        try {
            auditService.recordAs(actor.userId(), AuditAction.QR_DOWNLOADED, "REPORT_QR", reportId, Map.of("format", format));
        } catch (RuntimeException exception) {
            log.warn("Audit logging failed for QR download {}", reportId, exception);
        }
        return view(qrCode);
    }

    @Transactional(readOnly = true)
    public PublicReportView findPublic(String publicToken) {
        QrCode qrCode = qrCodeRepository.findByPublicTokenAndStatus(publicToken, QrCode.Status.ACTIVE)
                .orElseThrow(() -> new PublicQrUnavailableException(publicToken));
        Report report = qrCode.getReport();
        if (report.getStatus() != Report.Status.ACTIVE || report.getDeletedAt() != null) {
            throw new PublicQrUnavailableException(publicToken);
        }
        boolean hasPublicPdf = report.isPublicPdfEnabled() && activeObjectKey(report.getId()).isPresent();
        return new PublicReportView(
                report.getTestName(), report.getReportNumber(), report.getProductName(), report.getTestDate(), report.getResultSummary(),
                report.getOrganization().getName(), hasPublicPdf ? publicPdfPath(qrCode.getPublicToken()) : null);
    }

    @Transactional(readOnly = true)
    public URI publicPdf(String publicToken) {
        QrCode qrCode = qrCodeRepository.findByPublicTokenAndStatus(publicToken, QrCode.Status.ACTIVE)
                .orElseThrow(() -> new PublicQrUnavailableException(publicToken));
        Report report = qrCode.getReport();
        if (report.getStatus() != Report.Status.ACTIVE || report.getDeletedAt() != null || !report.isPublicPdfEnabled()) {
            throw new PublicQrUnavailableException(publicToken);
        }
        String objectKey = activeObjectKey(report.getId()).orElseThrow(() -> new PublicQrUnavailableException(publicToken));
        return objectStorage.presignGet(objectKey, PUBLIC_PDF_TTL);
    }

    private java.util.Optional<String> activeObjectKey(UUID reportId) {
        return jdbcTemplate.query("""
                        SELECT object_key FROM report_files
                        WHERE report_id = ? AND status = 'ACTIVE'
                        ORDER BY version DESC LIMIT 1
                        """,
                (resultSet, rowNum) -> resultSet.getString("object_key"), reportId).stream().findFirst();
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
        return new QrView(qrCode.getPublicToken(), publicBaseUrl + "/q/" + qrCode.getPublicToken());
    }

    private String publicPdfPath(String publicToken) {
        return "/q/" + publicToken + "/file";
    }

    private String newPublicToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

}

record QrView(String publicToken, String publicUrl) {
}

record PublicReportView(
        String testName,
        String reportNumber,
        String productName,
        java.time.LocalDate testDate,
        String resultSummary,
        String organizationName,
        String pdfUrl) {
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
