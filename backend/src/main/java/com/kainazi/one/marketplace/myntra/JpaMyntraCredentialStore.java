package com.kainazi.one.marketplace.myntra;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelConnectionRepository;
import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.shipping.CredentialCipher;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Reuses {@link CredentialCipher} and channel_connections.credentials_ciphertext. Every operation runs in its own
 * transaction so rotated tokens commit even if the caller's sync transaction later rolls back, and reads see other
 * threads' committed rotations.
 */
@Component
public class JpaMyntraCredentialStore implements MyntraCredentialStore {

    private final ChannelConnectionRepository connections;
    private final CredentialCipher cipher;
    private final ObjectMapper mapper;
    private final TransactionTemplate tx;

    public JpaMyntraCredentialStore(
            ChannelConnectionRepository connections,
            CredentialCipher cipher,
            ObjectMapper mapper,
            PlatformTransactionManager transactionManager) {
        this.connections = connections;
        this.cipher = cipher;
        this.mapper = mapper;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public MyntraCredentials load(UUID tenantId, UUID connectionId) {
        return tx.execute(status -> connections
                .findByIdAndTenantId(connectionId, tenantId)
                .filter(c -> c.getChannelType() == ChannelType.MYNTRA && c.isCredentialsConfigured())
                .map(c -> MyntraCredentials.parse(mapper, cipher.decrypt(c.getCredentialsCiphertext()))
                        .withContext(c.getId(), c.getTenantId()))
                .orElse(null));
    }

    @Override
    public void saveTokens(
            UUID tenantId, UUID connectionId, String accessToken, String refreshToken, Instant expiresAt) {
        tx.executeWithoutResult(status -> {
            ChannelConnection connection = connections
                    .findByIdAndTenantId(connectionId, tenantId)
                    .filter(c -> c.getChannelType() == ChannelType.MYNTRA)
                    .orElseThrow(() -> new MyntraException(
                            404, MyntraException.CONNECTION_CONTEXT_MISSING, "Myntra connection not found"));
            JsonNode current = mapper.readTree(cipher.decrypt(connection.getCredentialsCiphertext()));
            ObjectNode updated = current.isObject() ? (ObjectNode) current : mapper.createObjectNode();
            // Preserve every stored field (including unknown ones); only rotate token fields.
            updated.remove("connectionId");
            updated.remove("tenantId");
            put(updated, "accessToken", accessToken);
            put(updated, "refreshToken", refreshToken);
            if (expiresAt != null) {
                updated.put("tokenExpiresAt", expiresAt.toString());
            } else {
                updated.remove("tokenExpiresAt");
            }
            connection.rotateCredentials(cipher.encrypt(mapper.writeValueAsString(updated)), expiresAt, Instant.now());
            connections.save(connection);
        });
    }

    private static void put(ObjectNode node, String field, String value) {
        if (value == null || value.isBlank()) {
            node.remove(field);
        } else {
            node.put(field, value);
        }
    }
}
