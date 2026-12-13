package com.kainazi.one.marketplace.myntra;

import static org.assertj.core.api.Assertions.assertThat;

import com.kainazi.one.marketplace.myntra.MyntraDtos.AcceptOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.CancelItemsRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.CancelLine;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class MyntraIdempotencyKeyTest {

    @Test
    void eventTimeDoesNotChangeAcceptIdentity() {
        ObjectMapper mapper = JsonMapper.builder().build();
        MyntraOperationsService service = new MyntraOperationsService(
                null, null, null, null, null, null, mapper, null, null, null, null, null, null, null, null);
        UUID connection = UUID.randomUUID();
        AcceptOrderRequest a = new AcceptOrderRequest("2026-01-12 12:00:00", "WH1", List.of("L1"));
        AcceptOrderRequest b = new AcceptOrderRequest("2026-02-01 09:00:00", "WH1", List.of("L1"));
        String ka = service.idempotencyKey(connection, "accept:SO-1", null, a);
        String kb = service.idempotencyKey(connection, "accept:SO-1", null, b);
        assertThat(ka).isEqualTo(kb);
        AcceptOrderRequest otherWarehouse = new AcceptOrderRequest("2026-01-12 12:00:00", "WH2", List.of("L1"));
        assertThat(service.idempotencyKey(connection, "accept:SO-1", null, otherWarehouse)).isNotEqualTo(ka);
        AcceptOrderRequest otherLines = new AcceptOrderRequest("2026-01-12 12:00:00", "WH1", List.of("L2"));
        assertThat(service.idempotencyKey(connection, "accept:SO-1", null, otherLines)).isNotEqualTo(ka);
        CancelItemsRequest cancelA = new CancelItemsRequest(List.of(new CancelLine("L1", "oos")));
        CancelItemsRequest cancelB = new CancelItemsRequest(List.of(new CancelLine("L2", "oos")));
        assertThat(service.idempotencyKey(connection, "cancel:SO-1", null, cancelA))
                .isNotEqualTo(service.idempotencyKey(connection, "cancel:SO-1", null, cancelB));
    }
}
