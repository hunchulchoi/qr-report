package me.dgst.qrreport.organization;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "organizations")
public class Organization {

    public enum Status {
        ACTIVE,
        INACTIVE
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(name = "business_registration_number")
    private String businessRegistrationNumber;

    @Column(name = "logo_object_key")
    private String logoObjectKey;

    @Column(name = "logo_content_type")
    private String logoContentType;

    @Column(name = "logo_thumbnail_object_key", length = 1024)
    private String logoThumbnailObjectKey;

    @Column(name = "logo_thumbnail_content_type", length = 64)
    private String logoThumbnailContentType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.ACTIVE;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Organization() {
    }

    Organization(String name, String businessRegistrationNumber) {
        this.name = name;
        this.businessRegistrationNumber = businessRegistrationNumber;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getBusinessRegistrationNumber() {
        return businessRegistrationNumber;
    }

    public Status getStatus() {
        return status;
    }

    public String getLogoObjectKey() {
        return logoObjectKey;
    }

    public String getLogoContentType() {
        return logoContentType;
    }

    public String getLogoThumbnailObjectKey() {
        return logoThumbnailObjectKey;
    }

    public String getLogoThumbnailContentType() {
        return logoThumbnailContentType;
    }

    public boolean hasLogo() {
        return logoThumbnailObjectKey != null && !logoThumbnailObjectKey.isBlank();
    }

    void update(String name, String businessRegistrationNumber) {
        this.name = name;
        this.businessRegistrationNumber = businessRegistrationNumber;
    }

    void deactivate() {
        this.status = Status.INACTIVE;
    }

    void updateLogo(String logoObjectKey, String logoContentType,
            String logoThumbnailObjectKey, String logoThumbnailContentType) {
        this.logoObjectKey = logoObjectKey;
        this.logoContentType = logoContentType;
        this.logoThumbnailObjectKey = logoThumbnailObjectKey;
        this.logoThumbnailContentType = logoThumbnailContentType;
    }

    @PrePersist
    void setCreationTimestamps() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void setUpdatedAt() {
        updatedAt = Instant.now();
    }
}
