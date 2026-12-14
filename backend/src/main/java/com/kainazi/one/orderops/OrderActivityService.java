package com.kainazi.one.orderops;

import com.kainazi.one.tenancy.TenantContext;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderActivityService {

    private final OrderActivityEventRepository events;

    public OrderActivityService(OrderActivityEventRepository events) {
        this.events = events;
    }

    @Transactional
    public void record(UUID orderId, String eventType, Map<String, String> metadata) {
        record(orderId, eventType, metadata, null);
    }

    /**
     * Records an activity event. A non-blank {@code idempotencyKey} deduplicates retries/concurrent
     * winners for the same logical operation. When omitted, a unique key is allocated so every row
     * satisfies the NOT NULL unique constraint without implying dedupe.
     */
    @Transactional
    public void record(UUID orderId, String eventType, Map<String, String> metadata, String idempotencyKey) {
        UUID tenantId = TenantContext.tenantId();
        UUID actor = null;
        try {
            actor = TenantContext.userId();
        } catch (RuntimeException ignored) {
            // system / missing context
        }
        boolean dedupe = blankToNull(idempotencyKey) != null;
        String key = dedupe
                ? blankToNull(idempotencyKey)
                : eventType + ":" + UUID.randomUUID();
        if (dedupe && events.existsByTenantIdAndIdempotencyKey(tenantId, key)) {
            return;
        }
        String json = sanitize(metadata);
        try {
            events.saveAndFlush(new OrderActivityEvent(
                    UUID.randomUUID(), tenantId, orderId, eventType, actor, json, key, Instant.now()));
        } catch (DataIntegrityViolationException ex) {
            if (!dedupe) {
                throw ex;
            }
            // Concurrent insert of the same logical event — already recorded.
        }
    }

    @Transactional(readOnly = true)
    public List<OrderOpsDtos.ActivityResponse> timeline(UUID orderId) {
        return events.findByTenantIdAndOrderIdOrderByCreatedAtAsc(TenantContext.tenantId(), orderId).stream()
                .map(e -> new OrderOpsDtos.ActivityResponse(
                        e.getId(),
                        e.getOrderId(),
                        e.getEventType(),
                        e.getActorUserId(),
                        e.getMetadataJson(),
                        e.getCreatedAt()))
                .toList();
    }

    /** Builds a JSON object string with RFC-compliant string escaping (control chars included). */
    static String sanitize(Map<String, String> metadata) {
        if (metadata == null || metadata.isEmpty()) {
            return null;
        }
        Map<String, String> clean = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : metadata.entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey().toLowerCase();
            if (key.contains("token")
                    || key.contains("secret")
                    || key.contains("password")
                    || key.contains("authorization")
                    || key.contains("email")
                    || key.contains("phone")
                    || key.contains("address")) {
                continue;
            }
            String value = entry.getValue();
            if (value != null && value.length() > 200) {
                value = value.substring(0, 200);
            }
            clean.put(entry.getKey(), value == null ? "" : value);
        }
        if (clean.isEmpty()) {
            return null;
        }
        return clean.entrySet().stream()
                .map(e -> "\"" + escape(e.getKey()) + "\":\"" + escape(e.getValue()) + "\"")
                .collect(Collectors.joining(",", "{", "}"));
    }

    static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '"' -> out.append("\\\"");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
