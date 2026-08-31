package me.dgst.qrreport.report;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "report_files")
public class ReportFile {

    enum Status {
        ACTIVE,
        INACTIVE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false)
    private Report report;

    @Column(name = "object_key", nullable = false, unique = true)
    private String objectKey;

    @Column(name = "original_filename", nullable = false)
    private String originalFilename;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(nullable = false)
    private int version;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.ACTIVE;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReportFile() {
    }

    ReportFile(Report report, String objectKey, String originalFilename, long sizeBytes, int version) {
        this.report = report;
        this.objectKey = objectKey;
        this.originalFilename = originalFilename;
        this.contentType = "application/pdf";
        this.sizeBytes = sizeBytes;
        this.version = version;
    }

    UUID getReportId() {
        return report.getId();
    }

    String getObjectKey() {
        return objectKey;
    }

    int getVersion() {
        return version;
    }

    Status getStatus() {
        return status;
    }

    void deactivate() {
        status = Status.INACTIVE;
    }

    @PrePersist
    void setCreatedAt() {
        createdAt = Instant.now();
    }
}
