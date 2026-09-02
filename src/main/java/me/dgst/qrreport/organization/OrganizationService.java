package me.dgst.qrreport.organization;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;

import me.dgst.qrreport.audit.AuditAction;
import me.dgst.qrreport.audit.AuditService;
import me.dgst.qrreport.storage.ObjectStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import me.dgst.qrreport.auth.UserRole;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional
public class OrganizationService {

    private static final Logger log = LoggerFactory.getLogger(OrganizationService.class);
    private static final long MAX_LOGO_BYTES = 2L * 1024 * 1024;
    private static final Duration LOGO_URL_TTL = Duration.ofMinutes(10);
    private static final Duration LOGO_THUMBNAIL_URL_TTL = Duration.ofDays(7);
    private static final int THUMBNAIL_MAX_WIDTH = 320;
    private static final int THUMBNAIL_MAX_HEIGHT = 160;
    private static final long MAX_LOGO_PIXELS = 25_000_000L;

    private final OrganizationRepository organizationRepository;
    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final ObjectStorage objectStorage;

    public OrganizationService(
            OrganizationRepository organizationRepository,
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            ObjectStorage objectStorage) {
        this.organizationRepository = organizationRepository;
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.objectStorage = objectStorage;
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

    public void uploadLogo(UUID organizationId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new OrganizationLogoValidationException("로고 이미지 파일을 선택해 주세요.");
        }
        if (file.getSize() > MAX_LOGO_BYTES) {
            throw new OrganizationLogoValidationException("로고 이미지는 2MB 이하만 등록할 수 있습니다.");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException exception) {
            throw new OrganizationLogoValidationException("로고 이미지 파일을 읽을 수 없습니다.");
        }
        LogoFormat format = detectLogoFormat(content);
        byte[] thumbnail = createThumbnail(content);
        Organization organization = findOrganization(organizationId);
        String previousKey = organization.getLogoObjectKey();
        String previousThumbnailKey = organization.getLogoThumbnailObjectKey();
        String objectKey = "organizations/" + organizationId + "/logo/" + UUID.randomUUID() + "." + format.extension();
        String thumbnailKey = "organizations/" + organizationId + "/logo-thumbnail/" + UUID.randomUUID() + ".png";
        objectStorage.put(objectKey, new ByteArrayInputStream(content), content.length, format.contentType());
        try {
            objectStorage.put(thumbnailKey, new ByteArrayInputStream(thumbnail), thumbnail.length, "image/png");
        } catch (RuntimeException exception) {
            objectStorage.delete(objectKey);
            throw exception;
        }
        organization.updateLogo(objectKey, format.contentType(), thumbnailKey, "image/png");
        deletePreviousLogo(previousKey, organizationId);
        deletePreviousLogo(previousThumbnailKey, organizationId);
    }

    @Transactional(readOnly = true)
    public URI logoUrl(UUID organizationId) {
        Organization organization = findOrganization(organizationId);
        if (!organization.hasLogo()) {
            throw new OrganizationLogoNotFoundException(organizationId);
        }
        return objectStorage.presignGet(organization.getLogoObjectKey(), LOGO_URL_TTL);
    }

    @Transactional(readOnly = true)
    public URI logoThumbnailUrl(UUID organizationId) {
        Organization organization = findOrganization(organizationId);
        if (!organization.hasLogo()) {
            throw new OrganizationLogoNotFoundException(organizationId);
        }
        return objectStorage.presignGet(organization.getLogoThumbnailObjectKey(), LOGO_THUMBNAIL_URL_TTL);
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

    private LogoFormat detectLogoFormat(byte[] bytes) {
        if (bytes.length >= 8
                && (bytes[0] & 0xff) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4e && bytes[3] == 0x47
                && bytes[4] == 0x0d && bytes[5] == 0x0a && bytes[6] == 0x1a && bytes[7] == 0x0a) {
            return new LogoFormat("png", "image/png");
        }
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff) {
            return new LogoFormat("jpg", "image/jpeg");
        }
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return new LogoFormat("webp", "image/webp");
        }
        throw new OrganizationLogoValidationException("PNG, JPEG, WebP 이미지 파일만 등록할 수 있습니다.");
    }

    private byte[] createThumbnail(byte[] content) {
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(content));
            if (source == null || source.getWidth() <= 0 || source.getHeight() <= 0
                    || (long) source.getWidth() * source.getHeight() > MAX_LOGO_PIXELS) {
                throw new OrganizationLogoValidationException("이미지 크기가 올바르지 않거나 너무 큽니다.");
            }
            double scale = Math.min(1d, Math.min(
                    (double) THUMBNAIL_MAX_WIDTH / source.getWidth(),
                    (double) THUMBNAIL_MAX_HEIGHT / source.getHeight()));
            int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
            int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
            BufferedImage resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = resized.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                graphics.drawImage(source, 0, 0, width, height, null);
            } finally {
                graphics.dispose();
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            ImageIO.write(resized, "PNG", output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new OrganizationLogoValidationException("로고 이미지를 처리할 수 없습니다.");
        }
    }

    private void deletePreviousLogo(String key, UUID organizationId) {
        if (key == null) {
            return;
        }
        try {
            objectStorage.delete(key);
        } catch (RuntimeException exception) {
            log.warn("Previous organization logo cleanup failed for {}", organizationId, exception);
        }
    }

    private record LogoFormat(String extension, String contentType) {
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

final class OrganizationLogoValidationException extends IllegalArgumentException {

    OrganizationLogoValidationException(String message) {
        super(message);
    }
}

final class OrganizationLogoNotFoundException extends IllegalArgumentException {

    OrganizationLogoNotFoundException(UUID organizationId) {
        super("Organization logo not found: " + organizationId);
    }
}

record CreateOrganizationCommand(String name, String businessRegistrationNumber) {
}

record UpdateOrganizationCommand(String name, String businessRegistrationNumber) {
}

record CreateClientUserCommand(String email, String password, String displayName, UserRole role) {
}
