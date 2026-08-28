package me.dgst.qrreport.qr;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface QrCodeRepository extends JpaRepository<QrCode, UUID> {

    Optional<QrCode> findByReportId(UUID reportId);

    Optional<QrCode> findByPublicTokenAndStatus(String publicToken, QrCode.Status status);
}
