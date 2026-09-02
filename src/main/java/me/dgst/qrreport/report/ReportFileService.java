package me.dgst.qrreport.report;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import me.dgst.qrreport.audit.AuditAction;
import me.dgst.qrreport.audit.AuditService;
import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.auth.UserRole;
import me.dgst.qrreport.storage.ObjectStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional
public class ReportFileService {

    static final long MAX_FILE_SIZE = 30L * 1024 * 1024;
    private static final byte[] PDF_SIGNATURE = "%PDF-".getBytes();
    private static final Duration DOWNLOAD_URL_TTL = Duration.ofMinutes(5);
    private static final Logger log = LoggerFactory.getLogger(ReportFileService.class);

    private final ReportRepository reportRepository;
    private final ReportFileRepository reportFileRepository;
    private final ObjectStorage objectStorage;
    private final AuditService auditService;

    public ReportFileService(
            ReportRepository reportRepository,
            ReportFileRepository reportFileRepository,
            ObjectStorage objectStorage,
            AuditService auditService) {
        this.reportRepository = reportRepository;
        this.reportFileRepository = reportFileRepository;
        this.objectStorage = objectStorage;
        this.auditService = auditService;
    }

    public void upload(UUID reportId, MultipartFile file, AppUserPrincipal actor) {
        validate(file);
        Report report = findAuthorizedReport(reportId, actor);
        String objectKey = "reports/" + report.getId() + "/" + UUID.randomUUID() + ".pdf";
        boolean stored = false;
        try (InputStream input = file.getInputStream()) {
            objectStorage.put(objectKey, input, file.getSize(), "application/pdf");
            stored = true;

            reportFileRepository.findByReportIdAndStatus(reportId, ReportFile.Status.ACTIVE)
                    .forEach(ReportFile::deactivate);
            int version = reportFileRepository.findLatestVersion(reportId) + 1;
            reportFileRepository.saveAndFlush(new ReportFile(
                    report, objectKey, originalFilename(file), file.getSize(), version));
            recordUploadAudit(actor, reportId, version, file.getSize());
        } catch (IOException exception) {
            throw new ReportFileStorageException("Could not read uploaded PDF", exception);
        } catch (RuntimeException exception) {
            if (stored) {
                deleteAfterFailedDatabaseWrite(objectKey, exception);
            }
            throw exception;
        }
    }

    @Transactional
    public URI download(UUID reportId, AppUserPrincipal actor) {
        findAuthorizedReport(reportId, actor);
        ReportFile file = reportFileRepository.findFirstByReportIdAndStatusOrderByVersionDesc(reportId, ReportFile.Status.ACTIVE)
                .orElseThrow(() -> new ReportFileNotFoundException(reportId));
        URI url = objectStorage.presignGet(file.getObjectKey(), DOWNLOAD_URL_TTL);
        try {
            auditService.recordAs(actor.userId(), AuditAction.FILE_DOWNLOADED, "REPORT", reportId,
                    Map.of("version", file.getVersion()));
        } catch (RuntimeException exception) {
            log.warn("Audit logging failed for report file download {}", reportId, exception);
        }
        return url;
    }

    private void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ReportFileValidationException("PDF 파일을 선택해 주세요.");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ReportFileValidationException("PDF는 30MB 이하만 올릴 수 있습니다.");
        }
        if (!"application/pdf".equalsIgnoreCase(file.getContentType())) {
            throw new ReportFileValidationException("PDF 파일만 올릴 수 있습니다.");
        }
        try (InputStream input = file.getInputStream()) {
            if (!Arrays.equals(input.readNBytes(PDF_SIGNATURE.length), PDF_SIGNATURE)) {
                throw new ReportFileValidationException("올린 파일이 PDF가 아닙니다.");
            }
        } catch (IOException exception) {
            throw new ReportFileStorageException("Could not read uploaded PDF", exception);
        }
    }

    private void recordUploadAudit(AppUserPrincipal actor, UUID reportId, int version, long sizeBytes) {
        try {
            auditService.recordAs(actor.userId(), AuditAction.FILE_UPLOADED, "REPORT", reportId,
                    Map.of("version", version, "sizeBytes", sizeBytes));
        } catch (RuntimeException exception) {
            log.warn("Audit logging failed for report file upload {}", reportId, exception);
        }
    }

    private Report findAuthorizedReport(UUID reportId, AppUserPrincipal actor) {
        Report report = reportRepository.findByIdAndDeletedAtIsNull(reportId)
                .orElseThrow(() -> new ReportFileNotFoundException(reportId));
        if (actor == null) {
            throw new ReportFileNotFoundException(reportId);
        }
        if (actor.role() == UserRole.ADMIN) {
            return report;
        }
        if (actor.role() == UserRole.CLIENT) {
            if (report.getStatus() == Report.Status.ACTIVE
                    && report.getOrganization().getId().equals(actor.organizationId())) {
                return report;
            }
        }
        throw new ReportFileNotFoundException(reportId);
    }

    private String originalFilename(MultipartFile file) {
        String originalFilename = file.getOriginalFilename();
        return originalFilename == null || originalFilename.isBlank() ? "report.pdf" : originalFilename;
    }

    private void deleteAfterFailedDatabaseWrite(String objectKey, RuntimeException databaseFailure) {
        try {
            objectStorage.delete(objectKey);
        } catch (RuntimeException cleanupFailure) {
            log.error("Failed to remove private PDF object {} after database write failure", objectKey, cleanupFailure);
        }
        log.error("Database write failed after private PDF object {} was stored", objectKey, databaseFailure);
    }
}

final class ReportFileValidationException extends IllegalArgumentException {

    ReportFileValidationException(String message) {
        super(message);
    }
}

final class ReportFileNotFoundException extends IllegalArgumentException {

    ReportFileNotFoundException(UUID reportId) {
        super("Report file not found: " + reportId);
    }
}

final class ReportFileStorageException extends IllegalStateException {

    ReportFileStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
