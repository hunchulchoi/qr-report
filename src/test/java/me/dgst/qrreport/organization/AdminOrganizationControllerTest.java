package me.dgst.qrreport.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.UUID;

import me.dgst.qrreport.auth.AppUserPrincipal;
import me.dgst.qrreport.auth.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class AdminOrganizationControllerTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("qr_report_organization_controller_test")
            .withUsername("qr_report_organization_controller_test")
            .withPassword("qr_report_organization_controller_test");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrganizationService organizationService;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearData() {
        jdbcTemplate.update("DELETE FROM audit_logs");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM organizations");
    }

    @Test
    void administratorCanListAndCreateOrganizations() throws Exception {
        mockMvc.perform(get("/admin/organizations").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/organizations/list"))
                .andExpect(model().attributeExists("organizations"));

        mockMvc.perform(post("/admin/organizations")
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf())
                        .param("name", "Acme Cosmetics")
                        .param("businessRegistrationNumber", "123-45-67890"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/organizations"));

        assertThat(organizationRepository.findAll()).singleElement()
                .extracting(Organization::getName)
                .isEqualTo("Acme Cosmetics");
    }

    @Test
    void administratorCanEditOrganizationCreateClientUserAndDeactivateIt() throws Exception {
        UUID organizationId = organizationService.create(new CreateOrganizationCommand("Acme Cosmetics", "123-45-67890"));

        mockMvc.perform(get("/admin/organizations/{id}", organizationId).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/organizations/form"))
                .andExpect(model().attributeExists("organization", "users"));

        mockMvc.perform(post("/admin/organizations/{id}", organizationId)
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf())
                        .param("name", "Renamed Acme")
                        .param("businessRegistrationNumber", "000-00-00000"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/organizations/" + organizationId));

        mockMvc.perform(post("/admin/organizations/{id}/users", organizationId)
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf())
                        .param("email", "Member@Example.com")
                        .param("password", "safe-password")
                        .param("displayName", "Member"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/organizations/" + organizationId));

        mockMvc.perform(post("/admin/organizations/{id}/deactivate", organizationId)
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/organizations"));

        Organization organization = organizationRepository.findById(organizationId).orElseThrow();
        assertThat(organization.getName()).isEqualTo("Renamed Acme");
        assertThat(organization.getStatus()).isEqualTo(Organization.Status.INACTIVE);
        assertThat(jdbcTemplate.queryForObject("SELECT email FROM users", String.class)).isEqualTo("member@example.com");
    }

    @Test
    void administratorReceivesActionableFormErrorForInvalidCustomerEmail() throws Exception {
        UUID organizationId = organizationService.create(new CreateOrganizationCommand("Acme Cosmetics", null));

        mockMvc.perform(post("/admin/organizations/{id}/users", organizationId)
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf())
                        .param("email", "")
                        .param("password", "safe-password")
                        .param("displayName", "Member"))
                .andExpect(status().isBadRequest())
                .andExpect(view().name("admin/organizations/form"))
                .andExpect(model().attribute("error", "Enter a valid, unique email address and try again."));
    }

    @Test
    void missingOrganizationAccountPathReturnsNotFound() throws Exception {
        mockMvc.perform(post("/admin/organizations/{id}/users", UUID.randomUUID())
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf())
                        .param("email", "member@example.com")
                        .param("password", "safe-password")
                        .param("displayName", "Member"))
                .andExpect(status().isNotFound());
    }

    @Test
    void administratorReceivesActionableListErrorForBlankOrganizationNameOnCreate() throws Exception {
        mockMvc.perform(post("/admin/organizations")
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf())
                        .param("name", " ")
                        .param("businessRegistrationNumber", "123-45-67890"))
                .andExpect(status().isBadRequest())
                .andExpect(view().name("admin/organizations/list"))
                .andExpect(model().attribute("error", "Enter an organization name and try again."));
    }

    @Test
    void administratorReceivesActionableFormErrorForBlankOrganizationNameOnUpdate() throws Exception {
        UUID organizationId = organizationService.create(new CreateOrganizationCommand("Acme Cosmetics", null));

        mockMvc.perform(post("/admin/organizations/{id}", organizationId)
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf())
                        .param("name", " ")
                        .param("businessRegistrationNumber", "123-45-67890"))
                .andExpect(status().isBadRequest())
                .andExpect(view().name("admin/organizations/form"))
                .andExpect(model().attribute("error", "Enter an organization name and try again."));
    }

    @Test
    void administratorReceivesActionableFormErrorForDuplicateCustomerEmail() throws Exception {
        UUID organizationId = organizationService.create(new CreateOrganizationCommand("Acme Cosmetics", null));
        organizationService.createClientUser(organizationId,
                new CreateClientUserCommand("member@example.com", "safe-password", "Member", me.dgst.qrreport.auth.UserRole.CLIENT));

        mockMvc.perform(post("/admin/organizations/{id}/users", organizationId)
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf())
                        .param("email", "Member@Example.com")
                        .param("password", "safe-password")
                        .param("displayName", "Other Member"))
                .andExpect(status().isBadRequest())
                .andExpect(view().name("admin/organizations/form"))
                .andExpect(model().attribute("error", "Enter a valid, unique email address and try again."));
    }

    @Test
    void deactivationAuditRecordsTheAuthenticatedAdministrator() throws Exception {
        UUID organizationId = organizationService.create(new CreateOrganizationCommand("Acme Cosmetics", null));
        AppUser administrator = appUserRepository.save(new AppUser(
                null,
                "admin@example.com",
                new BCryptPasswordEncoder().encode("safe-password"),
                "Administrator",
                UserRole.ADMIN));

        mockMvc.perform(post("/admin/organizations/{id}/deactivate", organizationId)
                        .with(user(new AppUserPrincipal(administrator.getId(), null, "admin@example.com", UserRole.ADMIN)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/organizations"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT actor_id FROM audit_logs WHERE action = 'ORGANIZATION_DEACTIVATED'", UUID.class))
                .isEqualTo(administrator.getId());
    }
}
