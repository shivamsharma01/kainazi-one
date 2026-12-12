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
@Table(name = "myntra_tag_loop_jobs")
public class TagLoopJob {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false, length = 36)
    private UUID channelConnectionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TagLoopJobStatus status;

    @Column(name = "source_filename", length = 255)
    private String sourceFilename;

    @Column(name = "source_checksum", length = 64)
    private String sourceChecksum;

    @Column(name = "source_byte_size")
    private Long sourceByteSize;

    @Column(name = "source_storage_key", length = 160)
    private String sourceStorageKey;

    @Column(name = "source_sheet_name", length = 120)
    private String sourceSheetName;

    @Column(name = "source_header_row_index")
    private Integer sourceHeaderRowIndex;

    @Column(name = "source_pack_log_col")
    private Integer sourcePackLogCol;

    @Column(name = "source_sku_col")
    private Integer sourceSkuCol;

    @Column(name = "template_id", length = 36)
    private UUID templateId;

    @Column(name = "template_checksum", length = 64)
    private String templateChecksum;

    @Column(name = "template_header_fingerprint", length = 512)
    private String templateHeaderFingerprint;

    @Column(name = "start_tag_loop", length = 120)
    private String startTagLoop;

    @Column(name = "sequence_rule", nullable = false, length = 64)
    private String sequenceRule = TagLoopSequenceService.RULE_SELLER_CONFIRMED_CONSECUTIVE;

    @Column(name = "generated_storage_key", length = 160)
    private String generatedStorageKey;

    @Column(name = "generated_checksum", length = 64)
    private String generatedChecksum;

    @Column(name = "generated_byte_size")
    private Long generatedByteSize;

    @Column(name = "reupload_storage_key", length = 160)
    private String reuploadStorageKey;

    @Column(name = "reupload_checksum", length = 64)
    private String reuploadChecksum;

    @Column(name = "reupload_match")
    private Boolean reuploadMatch;

    @Column(name = "source_row_count", nullable = false)
    private int sourceRowCount;

    @Column(name = "eligible_row_count", nullable = false)
    private int eligibleRowCount;

    @Column(name = "rejected_row_count", nullable = false)
    private int rejectedRowCount;

    @Column(name = "warning_count", nullable = false)
    private int warningCount;

    @Column(name = "processing_lock_token", length = 36)
    private UUID processingLockToken;

    @Column(name = "processing_locked_at")
    private Instant processingLockedAt;

    @Column(name = "created_by_user_id", length = 36)
    private UUID createdByUserId;

    @Column(name = "confirmed_by_user_id", length = 36)
    private UUID confirmedByUserId;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TagLoopJob() {
    }

    public TagLoopJob(UUID id, UUID tenantId, UUID channelConnectionId, UUID createdByUserId, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.status = TagLoopJobStatus.CREATED;
        this.createdByUserId = createdByUserId;
        this.createdAt = now;
        this.updatedAt = now;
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

    public TagLoopJobStatus getStatus() {
        return status;
    }

    public void setStatus(TagLoopJobStatus status) {
        this.status = status;
    }

    public String getSourceFilename() {
        return sourceFilename;
    }

    public String getSourceChecksum() {
        return sourceChecksum;
    }

    public Long getSourceByteSize() {
        return sourceByteSize;
    }

    public String getSourceStorageKey() {
        return sourceStorageKey;
    }

    public String getSourceSheetName() {
        return sourceSheetName;
    }

    public Integer getSourceHeaderRowIndex() {
        return sourceHeaderRowIndex;
    }

    public Integer getSourcePackLogCol() {
        return sourcePackLogCol;
    }

    public Integer getSourceSkuCol() {
        return sourceSkuCol;
    }

    public UUID getTemplateId() {
        return templateId;
    }

    public String getTemplateChecksum() {
        return templateChecksum;
    }

    public String getTemplateHeaderFingerprint() {
        return templateHeaderFingerprint;
    }

    public String getStartTagLoop() {
        return startTagLoop;
    }

    public String getSequenceRule() {
        return sequenceRule;
    }

    public String getGeneratedStorageKey() {
        return generatedStorageKey;
    }

    public String getGeneratedChecksum() {
        return generatedChecksum;
    }

    public Long getGeneratedByteSize() {
        return generatedByteSize;
    }

    public String getReuploadStorageKey() {
        return reuploadStorageKey;
    }

    public String getReuploadChecksum() {
        return reuploadChecksum;
    }

    public Boolean getReuploadMatch() {
        return reuploadMatch;
    }

    public int getSourceRowCount() {
        return sourceRowCount;
    }

    public int getEligibleRowCount() {
        return eligibleRowCount;
    }

    public int getRejectedRowCount() {
        return rejectedRowCount;
    }

    public int getWarningCount() {
        return warningCount;
    }

    public UUID getProcessingLockToken() {
        return processingLockToken;
    }

    public Instant getProcessingLockedAt() {
        return processingLockedAt;
    }

    public UUID getCreatedByUserId() {
        return createdByUserId;
    }

    public UUID getConfirmedByUserId() {
        return confirmedByUserId;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }

    public void applySource(
            String filename,
            String checksum,
            long byteSize,
            String storageKey,
            String sheetName,
            int headerRowIndex,
            int packLogCol,
            int skuCol,
            int sourceRowCount,
            Instant now) {
        TagLoopJobStatusTransitions.requireAllowed(this.status, TagLoopJobStatus.SOURCE_LOADED);
        this.sourceFilename = filename;
        this.sourceChecksum = checksum;
        this.sourceByteSize = byteSize;
        this.sourceStorageKey = storageKey;
        this.sourceSheetName = sheetName;
        this.sourceHeaderRowIndex = headerRowIndex;
        this.sourcePackLogCol = packLogCol;
        this.sourceSkuCol = skuCol;
        this.sourceRowCount = sourceRowCount;
        this.startTagLoop = null;
        clearGeneratedArtifacts(now);
        this.status = TagLoopJobStatus.SOURCE_LOADED;
        this.updatedAt = now;
    }

    public void applyTemplate(UUID templateId, String checksum, String fingerprint, Instant now) {
        TagLoopJobStatus next = TagLoopJobStatus.TEMPLATE_READY;
        TagLoopJobStatusTransitions.requireAllowed(this.status, next);
        this.templateId = templateId;
        this.templateChecksum = checksum;
        this.templateHeaderFingerprint = fingerprint;
        this.status = next;
        this.updatedAt = now;
    }

    public void applyReconcileCounts(int eligible, int rejected, int warnings, Instant now) {
        TagLoopJobStatusTransitions.requireAllowed(this.status, TagLoopJobStatus.RECONCILED);
        this.eligibleRowCount = eligible;
        this.rejectedRowCount = rejected;
        this.warningCount = warnings;
        this.status = TagLoopJobStatus.RECONCILED;
        this.updatedAt = now;
    }

    public void applyAssignment(String startTagLoop, Instant now) {
        TagLoopJobStatusTransitions.requireAllowed(this.status, TagLoopJobStatus.ASSIGNED);
        this.startTagLoop = startTagLoop;
        clearGeneratedArtifacts(now);
        this.status = TagLoopJobStatus.ASSIGNED;
        this.updatedAt = now;
    }

    public void applyGenerated(String storageKey, String checksum, long byteSize, Instant now) {
        TagLoopJobStatusTransitions.requireAllowed(this.status, TagLoopJobStatus.GENERATED);
        this.generatedStorageKey = storageKey;
        this.generatedChecksum = checksum;
        this.generatedByteSize = byteSize;
        this.reuploadStorageKey = null;
        this.reuploadChecksum = null;
        this.reuploadMatch = null;
        this.status = TagLoopJobStatus.GENERATED;
        this.updatedAt = now;
    }

    /**
     * Stores reupload bytes/checksum. Only a matching upload advances to {@code REUPLOAD_VALIDATED};
     * a failed match leaves status unchanged (typically {@code GENERATED}) and sets {@code reuploadMatch=false}.
     */
    public void applyReupload(String storageKey, String checksum, boolean match, Instant now) {
        this.reuploadStorageKey = storageKey;
        this.reuploadChecksum = checksum;
        this.reuploadMatch = match;
        if (match) {
            TagLoopJobStatusTransitions.requireAllowed(this.status, TagLoopJobStatus.REUPLOAD_VALIDATED);
            this.status = TagLoopJobStatus.REUPLOAD_VALIDATED;
        }
        this.updatedAt = now;
    }

    public void markCompleted(UUID userId, Instant now) {
        TagLoopJobStatusTransitions.requireAllowed(this.status, TagLoopJobStatus.COMPLETED);
        this.confirmedByUserId = userId;
        this.confirmedAt = now;
        this.completedAt = now;
        this.status = TagLoopJobStatus.COMPLETED;
        this.updatedAt = now;
        this.processingLockToken = null;
        this.processingLockedAt = null;
    }

    /** Drops current workbook/reupload artifacts so downloads cannot serve a stale assignment. */
    public void clearGeneratedArtifacts(Instant now) {
        this.generatedStorageKey = null;
        this.generatedChecksum = null;
        this.generatedByteSize = null;
        this.reuploadStorageKey = null;
        this.reuploadChecksum = null;
        this.reuploadMatch = null;
        this.updatedAt = now;
    }

    public void markFailed(Instant now) {
        this.status = TagLoopJobStatus.FAILED;
        this.updatedAt = now;
        this.processingLockToken = null;
        this.processingLockedAt = null;
    }

    public void lock(UUID token, Instant now) {
        this.processingLockToken = token;
        this.processingLockedAt = now;
        this.updatedAt = now;
    }

    public void unlock(Instant now) {
        this.processingLockToken = null;
        this.processingLockedAt = null;
        this.updatedAt = now;
    }
}
