package com.kainazi.one.marketplace.myntra.tagloops;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "myntra_tag_loop_assignments")
public class TagLoopAssignment {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false, length = 36)
    private UUID channelConnectionId;

    @Column(name = "tag_loop_value", nullable = false, length = 120)
    private String tagLoopValue;

    @Column(name = "pack_log_id", length = 160)
    private String packLogId;

    @Column(name = "job_id", nullable = false, length = 36)
    private UUID jobId;

    @Column(name = "row_id", nullable = false, length = 36)
    private UUID rowId;

    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    @Column(name = "assigned_by_user_id", length = 36)
    private UUID assignedByUserId;

    protected TagLoopAssignment() {
    }

    public TagLoopAssignment(
            UUID id,
            UUID tenantId,
            UUID channelConnectionId,
            String tagLoopValue,
            String packLogId,
            UUID jobId,
            UUID rowId,
            Instant assignedAt,
            UUID assignedByUserId) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.tagLoopValue = tagLoopValue;
        this.packLogId = packLogId;
        this.jobId = jobId;
        this.rowId = rowId;
        this.assignedAt = assignedAt;
        this.assignedByUserId = assignedByUserId;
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

    public String getTagLoopValue() {
        return tagLoopValue;
    }

    public String getPackLogId() {
        return packLogId;
    }

    public UUID getJobId() {
        return jobId;
    }

    public UUID getRowId() {
        return rowId;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    public UUID getAssignedByUserId() {
        return assignedByUserId;
    }
}
