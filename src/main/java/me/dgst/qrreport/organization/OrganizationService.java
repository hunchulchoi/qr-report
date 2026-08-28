package me.dgst.qrreport.organization;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import me.dgst.qrreport.auth.UserRole;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OrganizationService {

    private final OrganizationRepository organizationRepository;
    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;

    public OrganizationService(
            OrganizationRepository organizationRepository,
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            JdbcTemplate jdbcTemplate) {
        this.organizationRepository = organizationRepository;
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.jdbcTemplate = jdbcTemplate;
    }

    public UUID create(CreateOrganizationCommand command) {
        return organizationRepository.save(new Organization(command.name(), command.businessRegistrationNumber())).getId();
    }

    public void update(UUID organizationId, UpdateOrganizationCommand command) {
        Organization organization = findOrganization(organizationId);
        organization.update(command.name(), command.businessRegistrationNumber());
    }

    public UUID createClientUser(UUID organizationId, CreateClientUserCommand command) {
        if (command.role() != UserRole.CLIENT) {
            throw new IllegalArgumentException("Customer accounts must have the CLIENT role");
        }
        Organization organization = findOrganization(organizationId);
        String email = command.email().toLowerCase(Locale.ROOT);
        if (appUserRepository.findByEmail(email).isPresent()) {
            throw new IllegalArgumentException("Email is already in use");
        }
        return appUserRepository.save(new AppUser(
                organization,
                email,
                passwordEncoder.encode(command.password()),
                command.displayName(),
                UserRole.CLIENT)).getId();
    }

    public void deactivate(UUID organizationId) {
        Organization organization = findOrganization(organizationId);
        organization.deactivate();
        jdbcTemplate.update("""
                        INSERT INTO audit_logs (id, action, target_type, target_id, change_summary)
                        VALUES (gen_random_uuid(), ?, ?, ?, ?)
                        """,
                "ORGANIZATION_DEACTIVATED", "ORGANIZATION", organizationId, "Organization deactivated");
    }

    @Transactional(readOnly = true)
    public List<Organization> findAll() {
        return organizationRepository.findAllByOrderByNameAsc();
    }

    @Transactional(readOnly = true)
    public Organization findById(UUID organizationId) {
        return findOrganization(organizationId);
    }

    @Transactional(readOnly = true)
    public List<AppUser> findUsers(UUID organizationId) {
        return appUserRepository.findAllByOrganizationIdOrderByEmailAsc(organizationId);
    }

    private Organization findOrganization(UUID organizationId) {
        return organizationRepository.findById(organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Organization not found"));
    }
}

record CreateOrganizationCommand(String name, String businessRegistrationNumber) {
}

record UpdateOrganizationCommand(String name, String businessRegistrationNumber) {
}

record CreateClientUserCommand(String email, String password, String displayName, UserRole role) {
}
