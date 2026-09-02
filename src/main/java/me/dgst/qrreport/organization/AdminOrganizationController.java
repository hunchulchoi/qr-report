package me.dgst.qrreport.organization;

import java.util.UUID;

import jakarta.servlet.http.HttpServletResponse;
import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.auth.UserRole;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

@Controller
@RequestMapping("/admin/organizations")
public class AdminOrganizationController {

    private final OrganizationService organizationService;

    public AdminOrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    String list(Model model) {
        model.addAttribute("organizations", organizationService.findAll());
        return "admin/organizations/list";
    }

    @PostMapping
    String create(
            @RequestParam String name,
            @RequestParam(required = false) String businessRegistrationNumber,
            Model model,
            HttpServletResponse response) {
        try {
            organizationService.create(new CreateOrganizationCommand(name, businessRegistrationNumber));
            return "redirect:/admin/organizations";
        } catch (OrganizationValidationException exception) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            model.addAttribute("organizations", organizationService.findAll());
            model.addAttribute("error", "Enter an organization name and try again.");
            return "admin/organizations/list";
        }
    }

    @GetMapping("/{organizationId}")
    String form(@PathVariable UUID organizationId, Model model) {
        model.addAttribute("organization", organizationService.findById(organizationId));
        model.addAttribute("users", organizationService.findUsers(organizationId));
        return "admin/organizations/form";
    }

    @PostMapping("/{organizationId}")
    String update(
            @PathVariable UUID organizationId,
            @RequestParam String name,
            @RequestParam(required = false) String businessRegistrationNumber,
            Model model,
            HttpServletResponse response) {
        try {
            organizationService.update(organizationId, new UpdateOrganizationCommand(name, businessRegistrationNumber));
            return "redirect:/admin/organizations/" + organizationId;
        } catch (OrganizationValidationException exception) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            addFormModel(organizationId, model);
            model.addAttribute("error", "Enter an organization name and try again.");
            return "admin/organizations/form";
        }
    }

    @PostMapping("/{organizationId}/users")
    String createClientUser(
            @PathVariable UUID organizationId,
            @RequestParam String email,
            @RequestParam String password,
            @RequestParam String displayName,
            Model model,
            HttpServletResponse response) {
        try {
            organizationService.createClientUser(organizationId,
                    new CreateClientUserCommand(email, password, displayName, UserRole.CLIENT));
            return "redirect:/admin/organizations/" + organizationId;
        } catch (OrganizationNotFoundException exception) {
            throw exception;
        } catch (IllegalArgumentException exception) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            addFormModel(organizationId, model);
            model.addAttribute("error", "Enter a valid, unique email address and try again.");
            return "admin/organizations/form";
        }
    }

    @PostMapping("/{organizationId}/logo")
    String uploadLogo(
            @PathVariable UUID organizationId,
            @RequestParam("logo") MultipartFile logo,
            Model model,
            HttpServletResponse response) {
        try {
            organizationService.uploadLogo(organizationId, logo);
            return "redirect:/admin/organizations/" + organizationId;
        } catch (OrganizationLogoValidationException exception) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            addFormModel(organizationId, model);
            model.addAttribute("error", exception.getMessage());
            return "admin/organizations/form";
        }
    }

    @PostMapping("/{organizationId}/deactivate")
    String deactivate(
            @PathVariable UUID organizationId,
            @AuthenticationPrincipal AppUserPrincipal actor) {
        organizationService.deactivate(organizationId, actor == null ? null : actor.userId());
        return "redirect:/admin/organizations";
    }

    private void addFormModel(UUID organizationId, Model model) {
        model.addAttribute("organization", organizationService.findById(organizationId));
        model.addAttribute("users", organizationService.findUsers(organizationId));
    }

    @ExceptionHandler(OrganizationNotFoundException.class)
    ResponseEntity<Void> organizationNotFound() {
        return ResponseEntity.notFound().build();
    }
}
