package me.dgst.qrreport.audit;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "audit_logs")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "actor_id")
    private UUID actorId;

    @Column(nullable = false)
    private String action;

    @Column(name = "target_type", nullable = false)
    private String targetType;

    @Column(name = "target_id")
    private UUID targetId;

    @Column(name = "change_summary")
    private String changeSummary;

    @Column(name = "ip_address")
    private String ipAddress;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AuditLog() {
    }

    AuditLog(UUID actorId, AuditAction action, String targetType, UUID targetId, String changeSummary, String ipAddress) {
        this.actorId = actorId;
        this.action = action.name();
        this.targetType = targetType;
        this.targetId = targetId;
        this.changeSummary = changeSummary;
        this.ipAddress = ipAddress;
        this.createdAt = Instant.now();
    }
}
