package me.dgst.qrreport.organization;

import java.util.UUID;

import me.dgst.qrreport.auth.UserRole;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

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
            @RequestParam(required = false) String businessRegistrationNumber) {
        organizationService.create(new CreateOrganizationCommand(name, businessRegistrationNumber));
        return "redirect:/admin/organizations";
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
            @RequestParam(required = false) String businessRegistrationNumber) {
        organizationService.update(organizationId, new UpdateOrganizationCommand(name, businessRegistrationNumber));
        return "redirect:/admin/organizations/" + organizationId;
    }

    @PostMapping("/{organizationId}/users")
    String createClientUser(
            @PathVariable UUID organizationId,
            @RequestParam String email,
            @RequestParam String password,
            @RequestParam String displayName) {
        organizationService.createClientUser(organizationId,
                new CreateClientUserCommand(email, password, displayName, UserRole.CLIENT));
        return "redirect:/admin/organizations/" + organizationId;
    }

    @PostMapping("/{organizationId}/deactivate")
    String deactivate(@PathVariable UUID organizationId) {
        organizationService.deactivate(organizationId);
        return "redirect:/admin/organizations";
    }
}
