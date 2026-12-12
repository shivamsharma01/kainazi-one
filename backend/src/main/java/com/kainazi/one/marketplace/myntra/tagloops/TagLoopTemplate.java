package com.kainazi.one.marketplace.myntra.tagloops;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "myntra_tag_loop_templates")
public class TagLoopTemplate {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false, length = 36)
    private UUID channelConnectionId;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "content_checksum", nullable = false, length = 64)
    private String contentChecksum;

    @Column(name = "byte_size", nullable = false)
    private long byteSize;

    @Column(name = "storage_key", nullable = false, length = 160)
    private String storageKey;

    @Column(name = "header_fingerprint", nullable = false, length = 512)
    private String headerFingerprint;

    @Column(name = "sheet_name", nullable = false, length = 120)
    private String sheetName;

    @Column(name = "header_row_index", nullable = false)
    private int headerRowIndex;

    @Column(name = "pack_log_col", nullable = false)
    private int packLogCol;

    @Column(name = "sku_col", nullable = false)
    private int skuCol;

    @Column(name = "tag_loop_col", nullable = false)
    private int tagLoopCol;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_by_user_id", length = 36)
    private UUID createdByUserId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected TagLoopTemplate() {
    }

    public TagLoopTemplate(
            UUID id,
            UUID tenantId,
            UUID channelConnectionId,
            String originalFilename,
            String contentChecksum,
            long byteSize,
            String storageKey,
            String headerFingerprint,
            String sheetName,
            int headerRowIndex,
            int packLogCol,
            int skuCol,
            int tagLoopCol,
            UUID createdByUserId,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.originalFilename = originalFilename;
        this.contentChecksum = contentChecksum;
        this.byteSize = byteSize;
        this.storageKey = storageKey;
        this.headerFingerprint = headerFingerprint;
        this.sheetName = sheetName;
        this.headerRowIndex = headerRowIndex;
        this.packLogCol = packLogCol;
        this.skuCol = skuCol;
        this.tagLoopCol = tagLoopCol;
        this.createdByUserId = createdByUserId;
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

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getContentChecksum() {
        return contentChecksum;
    }

    public long getByteSize() {
        return byteSize;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getHeaderFingerprint() {
        return headerFingerprint;
    }

    public String getSheetName() {
        return sheetName;
    }

    public int getHeaderRowIndex() {
        return headerRowIndex;
    }

    public int getPackLogCol() {
        return packLogCol;
    }

    public int getSkuCol() {
        return skuCol;
    }

    public int getTagLoopCol() {
        return tagLoopCol;
    }

    public boolean isActive() {
        return active;
    }

    public void deactivate() {
        this.active = false;
    }

    public UUID getCreatedByUserId() {
        return createdByUserId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
