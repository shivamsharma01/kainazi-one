package com.kainazi.one.marketplace.myntra;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MyntraPacketRefTest {

    @Test
    void fetchedThenReadyToShipAdvances() {
        MyntraPacketRef ref = registered();
        assertThat(ref.advance(MyntraPacketStatus.FETCHED, "{}", Instant.now())).isTrue();
        assertThat(ref.getStatus()).isEqualTo(MyntraPacketStatus.FETCHED);
        assertThat(ref.advance(MyntraPacketStatus.READY_TO_SHIP, null, Instant.now())).isTrue();
        assertThat(ref.getStatus()).isEqualTo(MyntraPacketStatus.READY_TO_SHIP);
    }

    @Test
    void staleFetchedDoesNotRegressReadyToShip() {
        MyntraPacketRef ref = registered();
        ref.advance(MyntraPacketStatus.FETCHED, "first", Instant.now());
        ref.advance(MyntraPacketStatus.READY_TO_SHIP, null, Instant.now());
        assertThat(ref.advance(MyntraPacketStatus.FETCHED, "stale", Instant.now())).isFalse();
        assertThat(ref.getStatus()).isEqualTo(MyntraPacketStatus.READY_TO_SHIP);
        assertThat(ref.getRawSummary()).isEqualTo("stale");
    }

    @Test
    void duplicateStatusDoesNotChangeStoredStatus() {
        MyntraPacketRef ref = registered();
        ref.advance(MyntraPacketStatus.FETCHED, "a", Instant.now());
        assertThat(ref.advance(MyntraPacketStatus.FETCHED, "b", Instant.now())).isFalse();
        assertThat(ref.getStatus()).isEqualTo(MyntraPacketStatus.FETCHED);
        assertThat(ref.getRawSummary()).isEqualTo("b");
    }

    @Test
    void registeredCannotSkipViaNull() {
        MyntraPacketRef ref = registered();
        assertThat(ref.advance(null, "x", Instant.now())).isFalse();
        assertThat(ref.getStatus()).isEqualTo(MyntraPacketStatus.REGISTERED);
    }

    @Test
    void documentsFetchedDoesNotRegressReadyToShip() {
        MyntraPacketRef ref = registered();
        ref.advance(MyntraPacketStatus.READY_TO_SHIP, null, Instant.now());
        assertThat(ref.advance(MyntraPacketStatus.DOCUMENTS_FETCHED, null, Instant.now())).isFalse();
        assertThat(ref.getStatus()).isEqualTo(MyntraPacketStatus.READY_TO_SHIP);
    }

    @Test
    void fetchedAndDocumentsFetchedMayReplaceAtSameRank() {
        MyntraPacketRef ref = registered();
        ref.advance(MyntraPacketStatus.FETCHED, null, Instant.now());
        assertThat(ref.advance(MyntraPacketStatus.DOCUMENTS_FETCHED, null, Instant.now())).isTrue();
        assertThat(ref.getStatus()).isEqualTo(MyntraPacketStatus.DOCUMENTS_FETCHED);
        assertThat(ref.advance(MyntraPacketStatus.FETCHED, "{}", Instant.now())).isTrue();
        assertThat(ref.getStatus()).isEqualTo(MyntraPacketStatus.FETCHED);
    }

    private static MyntraPacketRef registered() {
        Instant now = Instant.now();
        return new MyntraPacketRef(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, "P-1", null, now);
    }
}
