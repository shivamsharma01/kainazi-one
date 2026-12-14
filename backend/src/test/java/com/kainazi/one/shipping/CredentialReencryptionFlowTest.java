package com.kainazi.one.shipping;

import static org.assertj.core.api.Assertions.assertThat;

import com.kainazi.one.channel.ChannelAuthStatus;
import com.kainazi.one.channel.ChannelAuthType;
import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelConnectionRepository;
import com.kainazi.one.channel.ChannelConnectionStatus;
import com.kainazi.one.channel.ChannelSyncHealth;
import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.crypto.CredentialCipher;
import com.kainazi.one.identity.AccountStatus;
import com.kainazi.one.identity.Tenant;
import com.kainazi.one.identity.TenantRepository;
import com.kainazi.one.identity.UserAccount;
import com.kainazi.one.identity.UserAccountRepository;
import com.kainazi.one.identity.UserRole;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest
@Testcontainers
class CredentialReencryptionFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private CredentialCipher cipher;

    @Autowired
    private CredentialReencryptionService reencryption;

    @Autowired
    private ChannelConnectionRepository channels;

    @Autowired
    private CourierConfigurationRepository couriers;

    @Autowired
    private TenantRepository tenants;

    @Autowired
    private UserAccountRepository users;

    @Test
    void reencryptsLegacyStoredCredentialsIdempotentlyWithoutExposingPlaintext() {
        Instant now = Instant.now();
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        tenants.save(new Tenant(tenantId, "Cipher Tenant", "cipher-" + tenantId.toString().substring(0, 8), AccountStatus.ACTIVE, now, now));
        users.save(new UserAccount(
                userId,
                tenantId,
                "cipher-" + userId + "@cipher.test",
                "$2a$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUV",
                "Owner",
                UserRole.OWNER,
                AccountStatus.ACTIVE,
                now,
                now));

        String plaintext = "{\"apiKey\":\"rotate-secret-" + UUID.randomUUID() + "\"}";
        String legacy = cipher.encryptLegacyUnversioned(plaintext);
        assertThat(legacy).doesNotStartWith("v1:");
        assertThat(cipher.needsReencryption(legacy)).isTrue();

        UUID channelId = UUID.randomUUID();
        ChannelConnection connection = new ChannelConnection(
                channelId,
                tenantId,
                ChannelType.MYNTRA,
                "Rotate Channel",
                "ext-" + channelId.toString().substring(0, 8),
                ChannelConnectionStatus.ACTIVE,
                now,
                now);
        connection.applyCredentials(ChannelAuthType.API_KEY, legacy, null, "1", now);
        connection.markSync(ChannelSyncHealth.UNKNOWN, now);
        channels.save(connection);

        UUID courierId = UUID.randomUUID();
        CourierConfiguration courier = new CourierConfiguration(
                courierId,
                tenantId,
                CourierProviderCode.MOCK,
                "Rotate Courier",
                CourierConfigStatus.ACTIVE,
                CourierEnvironment.TEST,
                "{}",
                legacy,
                true,
                userId,
                now);
        couriers.save(courier);

        assertThat(reencryption.countPendingReencryption().total()).isGreaterThanOrEqualTo(2);

        CredentialReencryptionService.ReencryptSummary first = reencryption.reencryptAll();
        assertThat(first.channelUpdated()).isGreaterThanOrEqualTo(1);
        assertThat(first.courierUpdated()).isGreaterThanOrEqualTo(1);
        assertThat(first.migrationComplete()).isTrue();
        assertThat(first.totalRemaining()).isZero();
        assertThat(reencryption.countPendingReencryption().isClear()).isTrue();

        ChannelConnection afterChannel = channels.findById(channelId).orElseThrow();
        CourierConfiguration afterCourier = couriers.findById(courierId).orElseThrow();
        assertThat(afterChannel.getCredentialsCiphertext()).startsWith("v1:" + cipher.activeKeyId() + ":");
        assertThat(afterCourier.getCredentialsCiphertext()).startsWith("v1:" + cipher.activeKeyId() + ":");
        assertThat(cipher.decrypt(afterChannel.getCredentialsCiphertext())).isEqualTo(plaintext);
        assertThat(cipher.decrypt(afterCourier.getCredentialsCiphertext())).isEqualTo(plaintext);
        assertThat(cipher.needsReencryption(afterChannel.getCredentialsCiphertext())).isFalse();

        String channelCipher = afterChannel.getCredentialsCiphertext();
        String courierCipher = afterCourier.getCredentialsCiphertext();
        CredentialReencryptionService.ReencryptSummary second = reencryption.reencryptAll();
        assertThat(second.channelUpdated()).isZero();
        assertThat(second.courierUpdated()).isZero();
        assertThat(second.migrationComplete()).isTrue();
        assertThat(second.totalRemaining()).isZero();
        assertThat(channels.findById(channelId).orElseThrow().getCredentialsCiphertext()).isEqualTo(channelCipher);
        assertThat(couriers.findById(courierId).orElseThrow().getCredentialsCiphertext()).isEqualTo(courierCipher);
    }

    @Test
    void remainingCountIsExplicitVerificationNotInferredFromUpdatedZero() {
        Instant now = Instant.now();
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        tenants.save(new Tenant(
                tenantId, "Pending Cipher", "pend-" + tenantId.toString().substring(0, 8), AccountStatus.ACTIVE, now, now));
        users.save(new UserAccount(
                userId,
                tenantId,
                "pend-" + userId + "@cipher.test",
                "$2a$10$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUV",
                "Owner",
                UserRole.OWNER,
                AccountStatus.ACTIVE,
                now,
                now));

        String legacy = cipher.encryptLegacyUnversioned("{\"apiKey\":\"legacy-pending\"}");
        assertThat(cipher.needsReencryption(legacy)).isTrue();

        UUID channelId = UUID.randomUUID();
        ChannelConnection connection = new ChannelConnection(
                channelId,
                tenantId,
                ChannelType.AMAZON,
                "Pending Channel",
                "ext-" + channelId.toString().substring(0, 8),
                ChannelConnectionStatus.ACTIVE,
                now,
                now);
        connection.applyCredentials(ChannelAuthType.API_KEY, legacy, null, "1", now);
        channels.save(connection);

        assertThat(reencryption.countPendingReencryption().channelPending()).isGreaterThanOrEqualTo(1);

        CredentialReencryptionService.ReencryptSummary summary = reencryption.reencryptAll();
        assertThat(summary.migrationComplete()).isTrue();
        assertThat(summary.totalRemaining()).isZero();
        assertThat(reencryption.countPendingReencryption().isClear()).isTrue();
        // updated may be >0 on this pass; completion is defined by remaining=0 and failed=0.
        assertThat(summary.hasFailures()).isFalse();
    }
}
