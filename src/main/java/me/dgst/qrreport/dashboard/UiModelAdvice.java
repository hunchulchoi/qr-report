package me.dgst.qrreport.dashboard;

import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.auth.UserRole;
import me.dgst.qrreport.organization.OrganizationRepository;
import jakarta.servlet.http.HttpServletRequest;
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
    void addNavigationModel(org.springframework.ui.Model model, Authentication authentication, HttpServletRequest request) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AppUserPrincipal principal)) {
            model.addAttribute("isAdmin", false);
            model.addAttribute("isClient", false);
            return;
        }
        boolean admin = principal.role() == UserRole.ADMIN;
        boolean client = principal.role() == UserRole.CLIENT;
        model.addAttribute("isAdmin", admin);
        model.addAttribute("isClient", client);
        model.addAttribute("currentUserEmail", principal.email());
        model.addAttribute("globalQuery", request.getParameter("q"));
        if (admin) {
            model.addAttribute("searchAction", "/admin/reports");
            model.addAttribute("suggestUrl", "/admin/search/suggest");
        } else if (client) {
            model.addAttribute("searchAction", "/client/reports");
            model.addAttribute("suggestUrl", "/client/search/suggest");
        }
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
