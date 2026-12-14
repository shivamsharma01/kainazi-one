package com.kainazi.one.channel;

import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import com.kainazi.one.web.PageSorts;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ChannelConnectionService {

    private final ChannelConnectionRepository connections;

    public ChannelConnectionService(ChannelConnectionRepository connections) {
        this.connections = connections;
    }

    @Transactional(readOnly = true)
    public ChannelDtos.ChannelPageResponse list(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(400, "Page must be 0 or greater and size must be between 1 and 100");
        }
        Page<ChannelConnection> result = connections.findByTenantId(
                TenantContext.tenantId(),
                PageRequest.of(page, size, PageSorts.desc("createdAt")));
        return new ChannelDtos.ChannelPageResponse(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public List<UUID> findIdsByType(ChannelType channelType) {
        return connections.findIdsByTenantIdAndChannelType(TenantContext.tenantId(), channelType);
    }

    @Transactional(readOnly = true)
    public ChannelDtos.ChannelResponse get(UUID id) {
        return toResponse(requireOwned(id));
    }

    @Transactional
    public ChannelDtos.ChannelResponse create(ChannelDtos.CreateChannelRequest request) {
        UUID tenantId = TenantContext.tenantId();
        String displayName = request.displayName().trim();
        String externalAccountId = normalizeExternalId(request.externalAccountId());
        rejectDuplicateAccount(tenantId, request.channelType(), externalAccountId, null);
        Instant now = Instant.now();
        ChannelConnection saved = connections.save(new ChannelConnection(
                UUID.randomUUID(),
                tenantId,
                request.channelType(),
                displayName,
                externalAccountId,
                ChannelConnectionStatus.PENDING,
                now,
                now));
        return toResponse(saved);
    }

    @Transactional
    public ChannelDtos.ChannelResponse update(UUID id, ChannelDtos.UpdateChannelRequest request) {
        ChannelConnection connection = requireOwned(id);
        String displayName = request.displayName().trim();
        String externalAccountId = normalizeExternalId(request.externalAccountId());
        rejectDuplicateAccount(connection.getTenantId(), connection.getChannelType(), externalAccountId, connection.getId());
        connection.updateMetadata(displayName, externalAccountId, Instant.now());
        return toResponse(connections.save(connection));
    }

    @Transactional
    public ChannelDtos.ChannelResponse updateStatus(UUID id, ChannelDtos.UpdateChannelStatusRequest request) {
        ChannelStatusRules.requireAdministrativeStatus(request.status());
        ChannelConnection connection = requireOwned(id);
        connection.changeStatus(request.status(), Instant.now());
        return toResponse(connections.save(connection));
    }

    @Transactional(readOnly = true)
    public void requireOwnedConnection(UUID id) {
        requireOwned(id);
    }

    @Transactional(readOnly = true)
    public ChannelConnection requireOwnedEntity(UUID id) {
        return requireOwned(id);
    }

    @Transactional(readOnly = true)
    public ChannelConnection requireActiveOwnedEntity(UUID id) {
        ChannelConnection connection = requireOwned(id);
        if (connection.getStatus() != ChannelConnectionStatus.ACTIVE) {
            throw new ApiException(409, "Channel connection must be ACTIVE for marketplace operations");
        }
        return connection;
    }

    @Transactional
    public ChannelConnection save(ChannelConnection connection) {
        return connections.save(connection);
    }

    /** Unscoped lookup for public callback authentication (tenant comes from the row). */
    @Transactional(readOnly = true)
    public Optional<ChannelConnection> findById(UUID id) {
        return connections.findById(id);
    }

    @Transactional(readOnly = true)
    public Optional<ChannelConnection> findByTenantAndId(UUID tenantId, UUID id) {
        return connections.findByIdAndTenantId(id, tenantId);
    }

    @Transactional(readOnly = true)
    public List<ChannelConnection> listWithCredentials() {
        return connections.findAllWithCredentials();
    }

    @Transactional
    public void markSync(UUID tenantId, UUID connectionId, ChannelSyncHealth health) {
        connections.findByIdAndTenantId(connectionId, tenantId).ifPresent(connection -> {
            connection.markSync(health, Instant.now());
            connections.save(connection);
        });
    }

    @Transactional
    public void markAuth(
            UUID tenantId, UUID connectionId, boolean success, Instant tokenExpiresAt, String integrationVersion) {
        connections.findByIdAndTenantId(connectionId, tenantId).ifPresent(connection -> {
            Instant now = Instant.now();
            if (success) {
                connection.markAuthSuccess(tokenExpiresAt, integrationVersion, now);
            } else {
                connection.markAuthHealth(ChannelAuthStatus.INVALID, now);
            }
            connections.save(connection);
        });
    }

    private ChannelConnection requireOwned(UUID id) {
        return connections.findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Channel connection not found"));
    }

    private void rejectDuplicateAccount(
            UUID tenantId, ChannelType channelType, String externalAccountId, UUID currentId) {
        if (externalAccountId == null) {
            return;
        }
        boolean duplicate = currentId == null
                ? connections.existsByTenantIdAndChannelTypeAndExternalAccountId(tenantId, channelType, externalAccountId)
                : connections.existsByTenantIdAndChannelTypeAndExternalAccountIdAndIdNot(
                        tenantId, channelType, externalAccountId, currentId);
        if (duplicate) {
            throw new ApiException(409, "That marketplace account is already connected");
        }
    }

    private String normalizeExternalId(String externalAccountId) {
        if (externalAccountId == null) {
            return null;
        }
        String trimmed = externalAccountId.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private ChannelDtos.ChannelResponse toResponse(ChannelConnection connection) {
        return new ChannelDtos.ChannelResponse(
                connection.getId(),
                connection.getTenantId(),
                connection.getChannelType(),
                connection.getDisplayName(),
                connection.getExternalAccountId(),
                connection.getStatus(),
                connection.getAuthType(),
                connection.getAuthStatus(),
                connection.isCredentialsConfigured(),
                connection.getTokenExpiresAt(),
                connection.getLastAuthAt(),
                connection.getLastSyncAt(),
                connection.getSyncHealth(),
                connection.getIntegrationVersion(),
                connection.getCreatedAt(),
                connection.getUpdatedAt());
    }
}
