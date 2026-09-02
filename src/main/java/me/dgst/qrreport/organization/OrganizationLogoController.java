package me.dgst.qrreport.organization;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/organization-logos")
public class OrganizationLogoController {

    private static final String THUMBNAIL_CACHE_CONTROL = "public, max-age=86400, stale-while-revalidate=604800";

    private final OrganizationService organizationService;

    public OrganizationLogoController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping("/{organizationId}")
    ResponseEntity<Void> logo(@PathVariable UUID organizationId) {
        URI signedUrl = organizationService.logoThumbnailUrl(organizationId);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, signedUrl.toString())
                .header(HttpHeaders.CACHE_CONTROL, THUMBNAIL_CACHE_CONTROL)
                .build();
    }

    @ExceptionHandler({OrganizationNotFoundException.class, OrganizationLogoNotFoundException.class})
    ResponseEntity<Void> logoNotFound() {
        return ResponseEntity.notFound().build();
    }
}
