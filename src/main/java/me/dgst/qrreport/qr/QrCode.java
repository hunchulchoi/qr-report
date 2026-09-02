package me.dgst.qrreport.qr;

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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import me.dgst.qrreport.report.Report;

@Entity
@Table(name = "qr_codes")
public class QrCode {

    public enum Status {
        ACTIVE,
        INACTIVE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false)
    private Report report;

    @Column(name = "public_token", nullable = false, unique = true)
    private String publicToken;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.ACTIVE;

    @Column(name = "issued_by", nullable = false)
    private UUID issuedBy;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected QrCode() {
    }

    QrCode(Report report, String publicToken, UUID issuedBy) {
        this.report = report;
        this.publicToken = publicToken;
        this.issuedBy = issuedBy;
    }

    UUID getId() {
        return id;
    }

    UUID issuedBy() {
        return issuedBy;
    }

    Instant issuedAt() {
        return issuedAt;
    }

    Report getReport() {
        return report;
    }

    String getPublicToken() {
        return publicToken;
    }

    Status getStatus() {
        return status;
    }

    void activate() {
        status = Status.ACTIVE;
    }

    void deactivate() {
        status = Status.INACTIVE;
    }

    @PrePersist
    void setCreationTimestamps() {
        Instant now = Instant.now();
        issuedAt = now;
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void setUpdatedAt() {
        updatedAt = Instant.now();
    }
}
