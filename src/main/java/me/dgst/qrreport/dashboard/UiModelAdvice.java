package me.dgst.qrreport.dashboard;

import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.auth.UserRole;
import me.dgst.qrreport.organization.OrganizationRepository;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
class UiModelAdvice {

    private final OrganizationRepository organizationRepository;

    UiModelAdvice(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    @ModelAttribute
    void addNavigationModel(org.springframework.ui.Model model, Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AppUserPrincipal principal)) {
            model.addAttribute("isAdmin", false);
            model.addAttribute("isClient", false);
            return;
        }
        boolean client = principal.role() == UserRole.CLIENT;
        model.addAttribute("isAdmin", principal.role() == UserRole.ADMIN);
        model.addAttribute("isClient", client);
        model.addAttribute("currentUserEmail", principal.email());
        if (client && principal.organizationId() != null) {
            organizationRepository.findById(principal.organizationId())
                    .ifPresent(organization -> {
                        model.addAttribute("organizationName", organization.getName());
                        if (organization.hasLogo()) {
                            model.addAttribute("organizationLogoUrl", "/organization-logos/" + organization.getId());
                        }
                    });
        }
    }
}
