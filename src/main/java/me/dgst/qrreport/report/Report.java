package me.dgst.qrreport.report;

import java.time.Instant;
import java.time.LocalDate;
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
import me.dgst.qrreport.organization.Organization;

@Entity
@Table(name = "reports")
public class Report {

    public enum Status {
        DRAFT,
        ACTIVE,
        INACTIVE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @Column(name = "report_number", nullable = false, unique = true)
    private String reportNumber;

    @Column(name = "test_name", nullable = false)
    private String testName;

    @Column(name = "product_name", nullable = false)
    private String productName;

    @Column(name = "test_date")
    private LocalDate testDate;

    @Column(name = "result_summary")
    private String resultSummary;

    @Column(name = "test_institution")
    private String testInstitution;

    @Column(name = "test_period")
    private String testPeriod;

    @Column(name = "subject_count")
    private String subjectCount;

    @Column(name = "safety_result")
    private String safetyResult;

    @Column(name = "efficacy_data", columnDefinition = "TEXT")
    private String efficacyData;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.DRAFT;

    @Column(name = "public_pdf_enabled", nullable = false)
    private boolean publicPdfEnabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Report() {
    }

    Report(Organization organization, CreateReportCommand command) {
        this.organization = organization;
        apply(command.reportNumber(), command.productName(), command.testName(), command.testDate(), command.resultSummary(),
                command.testInstitution(), command.testPeriod(), command.subjectCount(), command.safetyResult(), command.efficacyData(),
                command.status(), command.publicPdfEnabled());
    }

    public UUID getId() {
        return id;
    }

    public Organization getOrganization() {
        return organization;
    }

    public String getReportNumber() {
        return reportNumber;
    }

    public String getTestName() {
        return testName;
    }

    public String getProductName() {
        return productName;
    }

    public LocalDate getTestDate() {
        return testDate;
    }

    public String getResultSummary() {
        return resultSummary;
    }

    public String getTestInstitution() {
        return testInstitution;
    }

    public String getTestPeriod() {
        return testPeriod;
    }

    public String getSubjectCount() {
        return subjectCount;
    }

    public String getSafetyResult() {
        return safetyResult;
    }

    public String getEfficacyData() {
        return efficacyData;
    }

    public Status getStatus() {
        return status;
    }

    public boolean isPublicPdfEnabled() {
        return publicPdfEnabled;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    void update(UpdateReportCommand command) {
        apply(command.reportNumber(), command.productName(), command.testName(), command.testDate(), command.resultSummary(),
                command.testInstitution(), command.testPeriod(), command.subjectCount(), command.safetyResult(), command.efficacyData(),
                command.status(), command.publicPdfEnabled());
    }

    private void apply(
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
            Status status,
            boolean publicPdfEnabled) {
        this.reportNumber = reportNumber;
        this.productName = productName;
        this.testName = testName;
        this.testDate = testDate;
        this.resultSummary = resultSummary;
        this.testInstitution = testInstitution;
        this.testPeriod = testPeriod;
        this.subjectCount = subjectCount;
        this.safetyResult = safetyResult;
        this.efficacyData = efficacyData;
        this.status = status;
        this.publicPdfEnabled = publicPdfEnabled;
    }

    @PrePersist
    void setCreationTimestamps() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void setUpdatedAt() {
        updatedAt = Instant.now();
    }
}
