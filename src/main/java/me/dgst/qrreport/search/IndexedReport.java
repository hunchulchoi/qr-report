package me.dgst.qrreport.search;

import java.time.Instant;
import java.util.UUID;

import me.dgst.qrreport.report.Report;

public record IndexedReport(
        UUID id,
        UUID organizationId,
        String organizationName,
        String reportNumber,
        String productName,
        String testName,
        String resultSummary,
        String status,
        boolean deleted,
        Instant createdAt) {

    public static IndexedReport from(Report report) {
        Instant createdAt = report.getCreatedAt() == null ? Instant.now() : report.getCreatedAt();
        return new IndexedReport(
                report.getId(),
                report.getOrganization().getId(),
                report.getOrganization().getName(),
                report.getReportNumber(),
                report.getProductName(),
                report.getTestName(),
                report.getResultSummary() == null ? "" : report.getResultSummary(),
                report.getStatus().name(),
                report.getDeletedAt() != null,
                createdAt);
    }
}
