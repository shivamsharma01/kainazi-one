package com.kainazi.one.marketplace.myntra;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Full verbatim body of a Myntra callback (the inbound event row only keeps 4000 chars). */
@Entity
@Table(name = "myntra_callback_payloads")
public class MyntraCallbackPayload {

    @Id
    @Column(name = "inbound_event_id", length = 36, nullable = false)
    private UUID inboundEventId;

    @Column(name = "tenant_id", nullable = false, length = 36)
    private UUID tenantId;

    @Column(name = "channel_connection_id", nullable = false, length = 36)
    private UUID channelConnectionId;

    @Column(name = "content_type", length = 120)
    private String contentType;

    @Column(name = "raw_body", nullable = false, columnDefinition = "MEDIUMTEXT")
    private String rawBody;

    @Column(name = "byte_size", nullable = false)
    private int byteSize;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected MyntraCallbackPayload() {
    }

    public MyntraCallbackPayload(
            UUID inboundEventId,
            UUID tenantId,
            UUID channelConnectionId,
            String contentType,
            String rawBody,
            int byteSize,
            Instant createdAt) {
        this.inboundEventId = inboundEventId;
        this.tenantId = tenantId;
        this.channelConnectionId = channelConnectionId;
        this.contentType = contentType;
        this.rawBody = rawBody;
        this.byteSize = byteSize;
        this.createdAt = createdAt;
    }

    public UUID getInboundEventId() {
        return inboundEventId;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getRawBody() {
        return rawBody;
    }

    public int getByteSize() {
        return byteSize;
    }
}
