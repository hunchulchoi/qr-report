package me.dgst.qrreport.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import me.dgst.qrreport.auth.UserRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
@Import(OrganizationServiceTest.ClientRouteTestController.class)
class OrganizationServiceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("qr_report_organization_test")
            .withUsername("qr_report_organization_test")
            .withPassword("qr_report_organization_test");

    @Autowired
    private OrganizationService organizationService;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void clearData() {
        jdbcTemplate.update("DELETE FROM audit_logs");
        jdbcTemplate.update("DELETE FROM users");
        jdbcTemplate.update("DELETE FROM organizations");
    }

    @Test
    void createsAnActiveOrganization() {
        UUID organizationId = organizationService.create(new CreateOrganizationCommand("Acme Cosmetics", "123-45-67890"));

        Organization organization = organizationRepository.findById(organizationId).orElseThrow();
        assertThat(organization.getName()).isEqualTo("Acme Cosmetics");
        assertThat(organization.getBusinessRegistrationNumber()).isEqualTo("123-45-67890");
        assertThat(organization.getStatus()).isEqualTo(Organization.Status.ACTIVE);
    }

    @Test
    void rejectsClientUserEmailThatDiffersOnlyByCaseFromAnExistingUser() {
        UUID organizationId = organizationService.create(new CreateOrganizationCommand("Acme Cosmetics", null));
        organizationService.createClientUser(organizationId,
                new CreateClientUserCommand("Member@Example.com", "safe-password", "Member", UserRole.CLIENT));

        assertThatThrownBy(() -> organizationService.createClientUser(organizationId,
                new CreateClientUserCommand("member@example.com", "safe-password", "Other member", UserRole.CLIENT)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void createsClientUserOnlyForAnExistingOrganizationAndStoresNormalizedHashedCredentials() {
        UUID missingOrganizationId = UUID.randomUUID();

        assertThatThrownBy(() -> organizationService.createClientUser(missingOrganizationId,
                new CreateClientUserCommand("Member@Example.com", "safe-password", "Member", UserRole.CLIENT)))
                .isInstanceOf(IllegalArgumentException.class);

        UUID organizationId = organizationService.create(new CreateOrganizationCommand("Acme Cosmetics", null));
        UUID userId = organizationService.createClientUser(organizationId,
                new CreateClientUserCommand("Member@Example.com", "safe-password", "Member", UserRole.CLIENT));

        AppUser user = appUserRepository.findById(userId).orElseThrow();
        assertThat(user.getOrganization().getId()).isEqualTo(organizationId);
        assertThat(user.getEmail()).isEqualTo("member@example.com");
        assertThat(user.getPasswordHash()).startsWith("$2").isNotEqualTo("safe-password");
    }

    @Test
    void rejectsAdminRoleThroughTheCustomerAccountEndpoint() {
        UUID organizationId = organizationService.create(new CreateOrganizationCommand("Acme Cosmetics", null));

        assertThatThrownBy(() -> organizationService.createClientUser(organizationId,
                new CreateClientUserCommand("admin@example.com", "safe-password", "Admin", UserRole.ADMIN)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deactivatingAnOrganizationBlocksItsMemberFromLoggingInAndRecordsAuditEvent() throws Exception {
        UUID organizationId = organizationService.create(new CreateOrganizationCommand("Acme Cosmetics", null));
        organizationService.createClientUser(organizationId,
                new CreateClientUserCommand("member@example.com", "safe-password", "Member", UserRole.CLIENT));

        organizationService.deactivate(organizationId);

        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "member@example.com")
                        .param("password", "safe-password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error"));
        assertThat(organizationRepository.findById(organizationId).orElseThrow().getStatus())
                .isEqualTo(Organization.Status.INACTIVE);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM audit_logs WHERE action = 'ORGANIZATION_DEACTIVATED' AND target_id = ?", Integer.class, organizationId))
                .isEqualTo(1);
    }

    @Test
    void deactivatingAnOrganizationRevokesAnExistingClientSession() throws Exception {
        UUID organizationId = organizationService.create(new CreateOrganizationCommand("Acme Cosmetics", null));
        organizationService.createClientUser(organizationId,
                new CreateClientUserCommand("member@example.com", "safe-password", "Member", UserRole.CLIENT));

        MvcResult login = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", "member@example.com")
                        .param("password", "safe-password"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession authenticatedSession = (MockHttpSession) login.getRequest().getSession(false);

        mockMvc.perform(get("/client/session-check").session(authenticatedSession))
                .andExpect(status().isOk())
                .andExpect(content().string("client"));

        organizationService.deactivate(organizationId);

        mockMvc.perform(get("/client/session-check").session(authenticatedSession))
                .andExpect(status().isForbidden());
    }

    @TestConfiguration(proxyBeanMethods = false)
    @RestController
    static class ClientRouteTestController {

        @GetMapping("/client/session-check")
        String clientSessionCheck() {
            return "client";
        }
    }
}
