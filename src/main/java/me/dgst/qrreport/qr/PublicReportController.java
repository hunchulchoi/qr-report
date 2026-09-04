package me.dgst.qrreport.qr;

import java.net.URI;

import me.dgst.qrreport.auth.AppUserPrincipal;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;

@Controller
public class PublicReportController {

    private final QrService qrService;

    public PublicReportController(QrService qrService) {
        this.qrService = qrService;
    }

    @GetMapping("/q/{token}")
    String bridge(@PathVariable String token, Model model) {
        model.addAttribute("bridge", qrService.findBridge(token));
        return "public/bridge";
    }

    @GetMapping("/q/{token}/view")
    String report(@PathVariable String token, @AuthenticationPrincipal AppUserPrincipal principal, Model model) {
        model.addAttribute("report", qrService.findForClient(token, principal));
        return "public/report";
    }

    @GetMapping("/q/{token}/file")
    ResponseEntity<Void> publicPdf(@PathVariable String token, @AuthenticationPrincipal AppUserPrincipal principal) {
        URI signedUrl = qrService.publicPdf(token, principal);
        return ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.LOCATION, signedUrl.toString()).build();
    }

    @ExceptionHandler(PublicQrUnavailableException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    String unavailable() {
        return "public/unavailable";
    }

}
