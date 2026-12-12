package com.kainazi.one.marketplace.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kainazi.one.marketplace.MarketplaceDtos;
import com.kainazi.one.marketplace.MarketplaceMockProperties;
import com.kainazi.one.marketplace.adapter.MarketplaceModels.NormalizedOrder;
import com.kainazi.one.web.ApiException;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class MockMarketplaceAdapterTest {

    private final JsonMapper mapper = JsonMapper.builder().build();
    private MarketplaceMockProperties properties;
    private MockMarketplaceAdapter adapter;

    @BeforeEach
    void setUp() {
        properties = new MarketplaceMockProperties();
        properties.setEnabled(true);
        properties.setMaxSeededOrders(2);
        adapter = new MockMarketplaceAdapter(properties, mapper);
    }

    @Test
    void scopesSeededOrdersByTenantAndConnection() {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID connectionA = UUID.randomUUID();
        UUID connectionB = UUID.randomUUID();
        adapter.seedOrder(tenantA, connectionA, seed("SHARED-1"));
        adapter.seedOrder(tenantB, connectionB, seed("SHARED-1"));

        NormalizedOrder fromA = adapter.fetchOrderDetail(creds(tenantA, connectionA), "SHARED-1");
        NormalizedOrder fromB = adapter.fetchOrderDetail(creds(tenantB, connectionB), "SHARED-1");

        assertThat(fromA.customerName()).isEqualTo("Buyer");
        assertThat(fromB.externalOrderId()).isEqualTo("SHARED-1");
        assertThatThrownBy(() -> adapter.fetchOrderDetail(creds(tenantA, connectionB), "SHARED-1"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(404));
    }

    @Test
    void disablesMockOperationsOutsidePermittedProfiles() {
        properties.setEnabled(false);

        assertThatThrownBy(() -> adapter.seedOrder(UUID.randomUUID(), UUID.randomUUID(), seed("X")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(403));
        assertThatThrownBy(() -> adapter.fetchOrders(creds(UUID.randomUUID(), UUID.randomUUID())))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(403));
    }

    @Test
    void boundsInMemorySeededData() {
        UUID tenant = UUID.randomUUID();
        UUID connection = UUID.randomUUID();
        adapter.seedOrder(tenant, connection, seed("O1"));
        adapter.seedOrder(tenant, connection, seed("O2"));
        adapter.seedOrder(tenant, connection, seed("O3"));

        assertThat(adapter.seededSize()).isEqualTo(2);
        assertThatThrownBy(() -> adapter.fetchOrderDetail(creds(tenant, connection), "O1"))
                .isInstanceOf(ApiException.class);
        assertThat(adapter.fetchOrderDetail(creds(tenant, connection), "O3").externalOrderId()).isEqualTo("O3");
    }

    private static MarketplaceDtos.MockSeedOrderRequest seed(String externalOrderId) {
        return new MarketplaceDtos.MockSeedOrderRequest(
                externalOrderId,
                null,
                "Buyer",
                null,
                null,
                new MarketplaceDtos.MockAddress("1 Road", null, "Delhi", "DL", "110001", "IN"),
                "INR",
                null,
                null,
                null,
                null,
                List.of(new MarketplaceDtos.MockSeedOrderItem(
                        "EXT-SKU", "EXT-WH", 1, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO)));
    }

    private String creds(UUID tenantId, UUID connectionId) {
        return """
                {"apiKey":"k","connectionId":"%s","tenantId":"%s"}
                """.formatted(connectionId, tenantId);
    }
}
