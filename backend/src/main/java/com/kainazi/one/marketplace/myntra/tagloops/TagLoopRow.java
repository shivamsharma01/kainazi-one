package com.kainazi.one.marketplace.myntra.tagloops;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "myntra_tag_loop_rows")
public class TagLoopRow {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "job_id", nullable = false, length = 36)
    private UUID jobId;

    @Column(name = "source_row_number", nullable = false)
    private int sourceRowNumber;

    @Column(name = "pack_log_id", length = 160)
    private String packLogId;

    @Column(name = "sku_code", length = 160)
    private String skuCode;

    @Column(name = "proposed_tag_loop", length = 120)
    private String proposedTagLoop;

    @Column(name = "assigned_tag_loop", length = 120)
    private String assignedTagLoop;

    @Enumerated(EnumType.STRING)
    @Column(name = "row_status", nullable = false, length = 32)
    private TagLoopRowStatus rowStatus;

    @Column(name = "issue_code", length = 64)
    private String issueCode;

    @Column(name = "issue_message", length = 500)
    private String issueMessage;

    @Column(name = "source_cells_json", columnDefinition = "TEXT")
    private String sourceCellsJson;

    @Column(name = "seller_edited", nullable = false)
    private boolean sellerEdited;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TagLoopRow() {
    }

    public TagLoopRow(
            UUID id,
            UUID tenantId,
            UUID jobId,
            int sourceRowNumber,
            String packLogId,
            String skuCode,
            TagLoopRowStatus rowStatus,
            String issueCode,
            String issueMessage,
            String sourceCellsJson,
            Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.jobId = jobId;
        this.sourceRowNumber = sourceRowNumber;
        this.packLogId = packLogId;
        this.skuCode = skuCode;
        this.rowStatus = rowStatus;
        this.issueCode = issueCode;
        this.issueMessage = issueMessage;
        this.sourceCellsJson = sourceCellsJson;
        this.sellerEdited = false;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getJobId() {
        return jobId;
    }

    public int getSourceRowNumber() {
        return sourceRowNumber;
    }

    public String getPackLogId() {
        return packLogId;
    }

    public String getSkuCode() {
        return skuCode;
    }

    public String getProposedTagLoop() {
        return proposedTagLoop;
    }

    public String getAssignedTagLoop() {
        return assignedTagLoop;
    }

    public TagLoopRowStatus getRowStatus() {
        return rowStatus;
    }

    public String getIssueCode() {
        return issueCode;
    }

    public String getIssueMessage() {
        return issueMessage;
    }

    public String getSourceCellsJson() {
        return sourceCellsJson;
    }

    public boolean isSellerEdited() {
        return sellerEdited;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void markEligible(Instant now) {
        this.rowStatus = TagLoopRowStatus.ELIGIBLE;
        this.issueCode = null;
        this.issueMessage = null;
        this.updatedAt = now;
    }

    public void markRejected(String code, String message, Instant now) {
        this.rowStatus = TagLoopRowStatus.REJECTED;
        this.issueCode = code;
        this.issueMessage = truncate(message);
        this.updatedAt = now;
    }

    public void markWarning(String code, String message, Instant now) {
        this.rowStatus = TagLoopRowStatus.WARNING;
        this.issueCode = code;
        this.issueMessage = truncate(message);
        this.updatedAt = now;
    }

    public void assign(String proposed, String assigned, boolean edited, Instant now) {
        this.proposedTagLoop = proposed;
        this.assignedTagLoop = assigned;
        this.sellerEdited = edited;
        this.rowStatus = TagLoopRowStatus.ASSIGNED;
        this.updatedAt = now;
    }

    public void exclude(Instant now) {
        this.rowStatus = TagLoopRowStatus.EXCLUDED;
        this.updatedAt = now;
    }

    private static String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= 500 ? message : message.substring(0, 500);
    }
}
