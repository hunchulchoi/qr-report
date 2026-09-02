package me.dgst.qrreport.report;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReportRepository extends JpaRepository<Report, UUID> {

    boolean existsByReportNumber(String reportNumber);

    Optional<Report> findByIdAndOrganizationIdAndStatusAndDeletedAtIsNull(
            UUID reportId,
            UUID organizationId,
            Report.Status status);

    Optional<Report> findByIdAndDeletedAtIsNull(UUID reportId);

    @Query("SELECT report FROM Report report JOIN FETCH report.organization WHERE report.deletedAt IS NULL")
    List<Report> findAllNotDeletedWithOrganization();

    @Query("""
            SELECT report FROM Report report
            WHERE report.organization.id = :organizationId
              AND report.status = 'ACTIVE'
              AND report.deletedAt IS NULL
              AND LOWER(report.reportNumber) LIKE CONCAT('%', :reportNumber, '%') ESCAPE '\\'
              AND LOWER(report.productName) LIKE CONCAT('%', :productName, '%') ESCAPE '\\'
              AND LOWER(report.testName) LIKE CONCAT('%', :testName, '%') ESCAPE '\\'
            """)
    Page<Report> searchActiveForOrganization(
            @Param("organizationId") UUID organizationId,
            @Param("reportNumber") String reportNumber,
            @Param("productName") String productName,
            @Param("testName") String testName,
            Pageable pageable);

    @Query("""
            SELECT report FROM Report report
            WHERE report.deletedAt IS NULL
              AND LOWER(report.reportNumber) LIKE CONCAT('%', :reportNumber, '%') ESCAPE '\\'
              AND LOWER(report.productName) LIKE CONCAT('%', :productName, '%') ESCAPE '\\'
              AND LOWER(report.testName) LIKE CONCAT('%', :testName, '%') ESCAPE '\\'
            """)
    Page<Report> searchForAdmin(
            @Param("reportNumber") String reportNumber,
            @Param("productName") String productName,
            @Param("testName") String testName,
            Pageable pageable);
}
