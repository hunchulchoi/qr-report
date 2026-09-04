package me.dgst.qrreport.qr;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import me.dgst.qrreport.auth.AppUserPrincipal;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class QrController {

    private static final int DEFAULT_PIXELS = 640;
    private final QrService qrService;
    private final QrImageRenderer qrImageRenderer;

    public QrController(QrService qrService, QrImageRenderer qrImageRenderer) {
        this.qrService = qrService;
        this.qrImageRenderer = qrImageRenderer;
    }

    @PostMapping("/admin/reports/{reportId}/qr")
    String issue(
            @PathVariable UUID reportId,
            @AuthenticationPrincipal AppUserPrincipal principal,
            RedirectAttributes redirectAttributes) {
        QrView qr = qrService.issue(reportId, principal);
        redirectAttributes.addFlashAttribute("publicQrUrl", qr.publicUrl());
        return "redirect:/admin/reports/" + reportId;
    }

    @GetMapping("/reports/{reportId}/qr.png")
    ResponseEntity<byte[]> png(@PathVariable UUID reportId, @AuthenticationPrincipal AppUserPrincipal principal) {
        QrView qr = qrService.download(reportId, principal, "PNG");
        return image(qrImageRenderer.png(qr.publicUrl(), DEFAULT_PIXELS, qr.productName(), qr.reportNumber()), MediaType.IMAGE_PNG, "report-qr.png");
    }

    @GetMapping("/reports/{reportId}/qr.svg")
    ResponseEntity<byte[]> svg(@PathVariable UUID reportId, @AuthenticationPrincipal AppUserPrincipal principal) {
        QrView qr = qrService.download(reportId, principal, "SVG");
        return image(qrImageRenderer.svg(qr.publicUrl(), DEFAULT_PIXELS, qr.productName(), qr.reportNumber()).getBytes(StandardCharsets.UTF_8),
                new MediaType("image", "svg+xml", StandardCharsets.UTF_8), "report-qr.svg");
    }

    private ResponseEntity<byte[]> image(byte[] body, MediaType contentType, String filename) {
        return ResponseEntity.ok()
                .contentType(contentType)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .body(body);
    }

    @ExceptionHandler(QrNotFoundException.class)
    ResponseEntity<Void> missingQr() {
        return ResponseEntity.notFound().build();
    }
}
