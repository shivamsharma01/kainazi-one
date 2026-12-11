package com.kainazi.one.channel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChannelConnectionServiceTest {

    @Mock
    private ChannelConnectionRepository connections;

    private ChannelConnectionService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ChannelConnectionService(connections);
        TenantContext.set(new TenantContext.TenantPrincipal(userId, tenantId, "OWNER", "owner@example.com"));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void createsPendingConnectionForCurrentTenant() {
        when(connections.existsByTenantIdAndChannelTypeAndExternalAccountId(tenantId, ChannelType.MYNTRA, "seller-1"))
                .thenReturn(false);
        when(connections.save(any(ChannelConnection.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ChannelDtos.ChannelResponse created = service.create(
                new ChannelDtos.CreateChannelRequest(ChannelType.MYNTRA, " Myntra Account 1 ", " seller-1 "));

        ArgumentCaptor<ChannelConnection> captor = ArgumentCaptor.forClass(ChannelConnection.class);
        verify(connections).save(captor.capture());
        assertEquals(tenantId, captor.getValue().getTenantId());
        assertEquals("Myntra Account 1", created.displayName());
        assertEquals("seller-1", created.externalAccountId());
        assertEquals(ChannelConnectionStatus.PENDING, created.status());
        assertEquals(ChannelType.MYNTRA, created.channelType());
    }

    @Test
    void rejectsDuplicateMarketplaceAccount() {
        when(connections.existsByTenantIdAndChannelTypeAndExternalAccountId(tenantId, ChannelType.MYNTRA, "seller-1"))
                .thenReturn(true);

        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.create(new ChannelDtos.CreateChannelRequest(ChannelType.MYNTRA, "Myntra Account 1", "seller-1")));

        assertEquals(409, ex.getStatus());
        verify(connections, never()).save(any());
    }

    @Test
    void updatesMetadataForOwnedConnection() {
        ChannelConnection existing = connection(ChannelConnectionStatus.PENDING, "seller-1");
        when(connections.findByIdAndTenantId(existing.getId(), tenantId)).thenReturn(Optional.of(existing));
        when(connections.existsByTenantIdAndChannelTypeAndExternalAccountIdAndIdNot(
                        tenantId, ChannelType.MYNTRA, "seller-2", existing.getId()))
                .thenReturn(false);
        when(connections.save(existing)).thenReturn(existing);

        ChannelDtos.ChannelResponse updated = service.update(
                existing.getId(), new ChannelDtos.UpdateChannelRequest("Myntra Main", "seller-2"));

        assertEquals("Myntra Main", updated.displayName());
        assertEquals("seller-2", updated.externalAccountId());
        assertEquals(ChannelConnectionStatus.PENDING, updated.status());
    }

    @Test
    void activatesAndDeactivatesConnection() {
        ChannelConnection existing = connection(ChannelConnectionStatus.PENDING, null);
        when(connections.findByIdAndTenantId(existing.getId(), tenantId)).thenReturn(Optional.of(existing));
        when(connections.save(existing)).thenReturn(existing);

        ChannelDtos.ChannelResponse activated = service.updateStatus(
                existing.getId(), new ChannelDtos.UpdateChannelStatusRequest(ChannelConnectionStatus.ACTIVE));
        assertEquals(ChannelConnectionStatus.ACTIVE, activated.status());

        ChannelDtos.ChannelResponse deactivated = service.updateStatus(
                existing.getId(), new ChannelDtos.UpdateChannelStatusRequest(ChannelConnectionStatus.INACTIVE));
        assertEquals(ChannelConnectionStatus.INACTIVE, deactivated.status());
    }

    @Test
    void rejectsInvalidStatusTransitionTarget() {
        ApiException ex = assertThrows(
                ApiException.class,
                () -> service.updateStatus(
                        UUID.randomUUID(), new ChannelDtos.UpdateChannelStatusRequest(ChannelConnectionStatus.ERROR)));
        assertEquals(400, ex.getStatus());
        verify(connections, never()).findByIdAndTenantId(any(), any());
    }

    @Test
    void rejectsInvalidPagination() {
        ApiException ex = assertThrows(ApiException.class, () -> service.list(-1, 20));
        assertEquals(400, ex.getStatus());
    }

    @Test
    void hidesConnectionsFromAnotherTenant() {
        UUID id = UUID.randomUUID();
        when(connections.findByIdAndTenantId(id, tenantId)).thenReturn(Optional.empty());

        ApiException ex = assertThrows(ApiException.class, () -> service.get(id));
        assertEquals(404, ex.getStatus());
    }

    private ChannelConnection connection(ChannelConnectionStatus status, String externalAccountId) {
        Instant now = Instant.now();
        return new ChannelConnection(
                UUID.randomUUID(),
                tenantId,
                ChannelType.MYNTRA,
                "Myntra Account 1",
                externalAccountId,
                status,
                now,
                now);
    }
}
