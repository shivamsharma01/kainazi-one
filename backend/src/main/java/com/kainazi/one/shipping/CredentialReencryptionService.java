package com.kainazi.one.shipping;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.crypto.CredentialCipher;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent re-encryption of stored marketplace and courier credentials onto the active key.
 * Never logs plaintext, ciphertext payloads, or key material.
 */
@Service
public class CredentialReencryptionService {

    private static final Logger log = LoggerFactory.getLogger(CredentialReencryptionService.class);

    private final CredentialCipher cipher;
    private final ChannelConnectionService channels;
    private final CourierConfigurationRepository couriers;

    public CredentialReencryptionService(
            CredentialCipher cipher,
            ChannelConnectionService channels,
            CourierConfigurationRepository couriers) {
        this.cipher = cipher;
        this.channels = channels;
        this.couriers = couriers;
    }

    @Transactional
    public ReencryptSummary reencryptAll() {
        int channelExamined = 0;
        int channelUpdated = 0;
        int channelFailed = 0;
        int courierExamined = 0;
        int courierUpdated = 0;
        int courierFailed = 0;

        Instant now = Instant.now();
        List<ChannelConnection> channelRows = channels.listWithCredentials();
        for (ChannelConnection connection : channelRows) {
            channelExamined++;
            try {
                String current = connection.getCredentialsCiphertext();
                if (!cipher.needsReencryption(current)) {
                    continue;
                }
                String rotated = cipher.reencryptIfNeeded(current);
                if (rotated == null || rotated.isBlank()) {
                    throw new ApiException(500, "Could not decrypt credentials");
                }
                connection.rotateCredentials(rotated, connection.getTokenExpiresAt(), now);
                channels.save(connection);
                channelUpdated++;
            } catch (RuntimeException ex) {
                channelFailed++;
                log.error(
                        "Credential re-encryption failed for channel connection id={} (no secret values logged)",
                        connection.getId());
            }
        }

        List<CourierConfiguration> courierRows = couriers.findAllWithCredentials();
        for (CourierConfiguration config : courierRows) {
            courierExamined++;
            try {
                String current = config.getCredentialsCiphertext();
                if (!cipher.needsReencryption(current)) {
                    continue;
                }
                String rotated = cipher.reencryptIfNeeded(current);
                if (rotated == null || rotated.isBlank()) {
                    throw new ApiException(500, "Could not decrypt credentials");
                }
                config.update(
                        config.getDisplayName(),
                        config.getStatus(),
                        config.getEnvironment(),
                        config.getCapabilitiesJson(),
                        rotated,
                        true,
                        now);
                couriers.save(config);
                courierUpdated++;
            } catch (RuntimeException ex) {
                courierFailed++;
                log.error(
                        "Credential re-encryption failed for courier configuration id={} (no secret values logged)",
                        config.getId());
            }
        }

        PendingCounts pending = countPendingReencryption();
        ReencryptSummary summary = new ReencryptSummary(
                channelExamined,
                channelUpdated,
                channelFailed,
                courierExamined,
                courierUpdated,
                courierFailed,
                pending.channelPending(),
                pending.courierPending());
        log.info(
                "Credential re-encryption complete: channels examined={} updated={} failed={} remaining={}; couriers examined={} updated={} failed={} remaining={}",
                summary.channelExamined(),
                summary.channelUpdated(),
                summary.channelFailed(),
                summary.channelRemaining(),
                summary.courierExamined(),
                summary.courierUpdated(),
                summary.courierFailed(),
                summary.courierRemaining());
        return summary;
    }

    /**
     * Counts stored credentials that are still legacy or encrypted under a non-active key id.
     * Unparseable ciphertext is counted as remaining (never treated as migrated).
     */
    @Transactional(readOnly = true)
    public PendingCounts countPendingReencryption() {
        int channelPending = 0;
        for (ChannelConnection connection : channels.listWithCredentials()) {
            if (stillNeedsReencryption(connection.getCredentialsCiphertext())) {
                channelPending++;
            }
        }
        int courierPending = 0;
        for (CourierConfiguration config : couriers.findAllWithCredentials()) {
            if (stillNeedsReencryption(config.getCredentialsCiphertext())) {
                courierPending++;
            }
        }
        return new PendingCounts(channelPending, courierPending);
    }

    private boolean stillNeedsReencryption(String ciphertext) {
        try {
            return cipher.needsReencryption(ciphertext);
        } catch (RuntimeException ex) {
            return true;
        }
    }

    public record PendingCounts(int channelPending, int courierPending) {
        public int total() {
            return channelPending + courierPending;
        }

        public boolean isClear() {
            return total() == 0;
        }
    }

    public record ReencryptSummary(
            int channelExamined,
            int channelUpdated,
            int channelFailed,
            int courierExamined,
            int courierUpdated,
            int courierFailed,
            int channelRemaining,
            int courierRemaining) {
        public boolean hasFailures() {
            return channelFailed > 0 || courierFailed > 0;
        }

        public boolean migrationComplete() {
            return !hasFailures() && channelRemaining == 0 && courierRemaining == 0;
        }

        public int totalUpdated() {
            return channelUpdated + courierUpdated;
        }

        public int totalRemaining() {
            return channelRemaining + courierRemaining;
        }
    }
}
