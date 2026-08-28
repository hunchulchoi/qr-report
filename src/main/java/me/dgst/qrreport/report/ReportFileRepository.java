package me.dgst.qrreport.report;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ReportFileRepository extends JpaRepository<ReportFile, UUID> {

    List<ReportFile> findByReportIdAndStatus(UUID reportId, ReportFile.Status status);

    Optional<ReportFile> findFirstByReportIdAndStatusOrderByVersionDesc(UUID reportId, ReportFile.Status status);

    @Query("SELECT COALESCE(MAX(file.version), 0) FROM ReportFile file WHERE file.report.id = :reportId")
    int findLatestVersion(@Param("reportId") UUID reportId);
}
