package me.dgst.qrreport.report;

import java.net.URI;
import java.util.UUID;

import me.dgst.qrreport.auth.AppUserPrincipal;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping
public class ReportFileController {

    private final ReportFileService reportFileService;

    public ReportFileController(ReportFileService reportFileService) {
        this.reportFileService = reportFileService;
    }

    @PostMapping("/admin/reports/{reportId}/file")
    String upload(
            @PathVariable UUID reportId,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal AppUserPrincipal principal,
            RedirectAttributes redirectAttributes) {
        try {
            reportFileService.upload(reportId, file, principal);
        } catch (ReportFileValidationException exception) {
            redirectAttributes.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/admin/reports/" + reportId;
    }

    @GetMapping("/reports/{reportId}/file")
    ResponseEntity<Void> download(@PathVariable UUID reportId, @AuthenticationPrincipal AppUserPrincipal principal) {
        URI signedDownloadUrl = reportFileService.download(reportId, principal);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, signedDownloadUrl.toString())
                .build();
    }

    @ExceptionHandler(ReportFileValidationException.class)
    ResponseEntity<Void> invalidFile() {
        return ResponseEntity.badRequest().build();
    }

    @ExceptionHandler(ReportFileNotFoundException.class)
    ResponseEntity<Void> missingFile() {
        return ResponseEntity.notFound().build();
    }
}
