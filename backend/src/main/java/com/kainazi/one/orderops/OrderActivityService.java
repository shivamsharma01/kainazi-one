package com.kainazi.one.orderops;

import com.kainazi.one.tenancy.TenantContext;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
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
        UUID tenantId = TenantContext.tenantId();
        UUID actor = null;
        try {
            actor = TenantContext.userId();
        } catch (RuntimeException ignored) {
            // system / missing context
        }
        String json = sanitize(metadata);
        events.save(new OrderActivityEvent(
                UUID.randomUUID(), tenantId, orderId, eventType, actor, json, Instant.now()));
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

    private static String sanitize(Map<String, String> metadata) {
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
            clean.put(entry.getKey(), value);
        }
        if (clean.isEmpty()) {
            return null;
        }
        return clean.entrySet().stream()
                .map(e -> "\"" + escape(e.getKey()) + "\":\"" + escape(e.getValue()) + "\"")
                .collect(Collectors.joining(",", "{", "}"));
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
