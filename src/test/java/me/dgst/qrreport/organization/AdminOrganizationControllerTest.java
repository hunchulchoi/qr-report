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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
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
}
