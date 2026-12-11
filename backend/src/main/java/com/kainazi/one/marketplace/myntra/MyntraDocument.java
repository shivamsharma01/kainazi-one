package com.kainazi.one.marketplace.myntra;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Metadata for a downloaded packet document; bytes live in LabelStorage under (tenant, storageKey). */
@Entity
@Table(name = "myntra_documents")
public class MyntraDocument {

    @Id
    @Column(length = 36, nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false, length = 36)
    private UUID channelConnectionId;

    @Column(name = "packet_id", nullable = false, length = 120)
    private String packetId;

    @Enumerated(EnumType.STRING)
    @Column(name = "doc_type", nullable = false, length = 32)
    private MyntraDocumentType docType;

    @Column(name = "storage_key", nullable = false, length = 160)
    private String storageKey;

    @Column(name = "content_type", length = 120)
    private String contentType;

    @Column(name = "byte_size", nullable = false)
    private long byteSize;

    @Column(nullable = false, length = 64)
    private String checksum;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected MyntraDocument() {
    }

    public MyntraDocument(
            UUID id,
            UUID tenantId,
            UUID channelConnectionId,
            String packetId,
            MyntraDocumentType docType,
            String storageKey,
            String contentType,
            long byteSize,
            String checksum,
            Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.packetId = packetId;
        this.docType = docType;
        this.storageKey = storageKey;
        this.contentType = contentType;
        this.byteSize = byteSize;
        this.checksum = checksum;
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

    public String getPacketId() {
        return packetId;
    }

    public MyntraDocumentType getDocType() {
        return docType;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getContentType() {
        return contentType;
    }

    public long getByteSize() {
        return byteSize;
    }

    public String getChecksum() {
        return checksum;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
