package me.dgst.qrreport.organization;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import me.dgst.qrreport.audit.AuditAction;
import me.dgst.qrreport.audit.AuditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import me.dgst.qrreport.auth.UserRole;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OrganizationService {

    private static final Logger log = LoggerFactory.getLogger(OrganizationService.class);

    private final OrganizationRepository organizationRepository;
    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public OrganizationService(
            OrganizationRepository organizationRepository,
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService) {
        this.organizationRepository = organizationRepository;
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    public UUID create(CreateOrganizationCommand command) {
        requireText(command.name(), "Organization name is required");
        return organizationRepository.save(new Organization(command.name(), command.businessRegistrationNumber())).getId();
    }

    public void update(UUID organizationId, UpdateOrganizationCommand command) {
        requireText(command.name(), "Organization name is required");
        Organization organization = findOrganization(organizationId);
        organization.update(command.name(), command.businessRegistrationNumber());
    }

    public UUID createClientUser(UUID organizationId, CreateClientUserCommand command) {
        if (command.role() != UserRole.CLIENT) {
            throw new IllegalArgumentException("Customer accounts must have the CLIENT role");
        }
        if (command.email() == null || !command.email().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Email is invalid");
        }
        requireText(command.password(), "Password is required");
        requireText(command.displayName(), "Display name is required");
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
        deactivate(organizationId, null);
    }

    public void deactivate(UUID organizationId, UUID actorId) {
        Organization organization = findOrganization(organizationId);
        organization.deactivate();
        try {
            auditService.recordAs(actorId, AuditAction.ORGANIZATION_DEACTIVATED, "ORGANIZATION", organizationId,
                    Map.of("status", "INACTIVE"));
        } catch (RuntimeException exception) {
            log.warn("Audit logging failed for organization deactivation {}", organizationId, exception);
        }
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
                .orElseThrow(() -> new OrganizationNotFoundException(organizationId));
    }

    private void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new OrganizationValidationException(message);
        }
    }
}

final class OrganizationNotFoundException extends IllegalArgumentException {

    OrganizationNotFoundException(UUID organizationId) {
        super("Organization not found: " + organizationId);
    }
}

final class OrganizationValidationException extends IllegalArgumentException {

    OrganizationValidationException(String message) {
        super(message);
    }
}

record CreateOrganizationCommand(String name, String businessRegistrationNumber) {
}

record UpdateOrganizationCommand(String name, String businessRegistrationNumber) {
}

record CreateClientUserCommand(String email, String password, String displayName, UserRole role) {
}
