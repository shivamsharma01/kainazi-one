package com.kainazi.one.marketplace.myntra.tagloops;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "myntra_tag_loop_audit_events")
public class TagLoopAuditEvent {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false, length = 36)
    private UUID channelConnectionId;

    @Column(name = "job_id", nullable = false, length = 36)
    private UUID jobId;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "actor_user_id", length = 36)
    private UUID actorUserId;

    @Column(name = "detail_json", columnDefinition = "TEXT")
    private String detailJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected TagLoopAuditEvent() {
    }

    public TagLoopAuditEvent(
            UUID id,
            UUID tenantId,
            UUID channelConnectionId,
            UUID jobId,
            String eventType,
            UUID actorUserId,
            String detailJson,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.jobId = jobId;
        this.eventType = eventType;
        this.actorUserId = actorUserId;
        this.detailJson = detailJson;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getChannelConnectionId() {
        return channelConnectionId;
    }

    public UUID getJobId() {
        return jobId;
    }

    public String getEventType() {
        return eventType;
    }

    public UUID getActorUserId() {
        return actorUserId;
    }

    public String getDetailJson() {
        return detailJson;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
