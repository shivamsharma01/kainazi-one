package com.kainazi.one.marketplace.myntra;

import java.net.URI;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Parsed (decrypted) Myntra connection credentials. The stored JSON is encrypted with CredentialCipher on
 * channel_connections.credentials_ciphertext.
 *
 * <p>{@code connectionId}/{@code tenantId} are injected after decryption by {@link MyntraCredentialEnricher}
 * and are never persisted. {@link #toString()} is masked on purpose: never log the raw record.
 */
public record MyntraCredentials(
        UUID connectionId,
        UUID tenantId,
        String merchantId,
        String secretKey,
        MyntraEnvironment environment,
        String baseUrl,
        String mockifyBaseUrl,
        String productionBaseUrl,
        boolean productionBaseUrlConfigured,
        String partnerStore,
        String mockingPartnerName,
        String accessToken,
        String refreshToken,
        Instant tokenExpiresAt,
        String callbackApiKey,
        InventoryAvailableMode inventoryAvailableMode,
        Integer processingSlaDefault) {

    public static final String DEFAULT_PARTNER_STORE = "Myntra";
    static final String CONTEXT_CONNECTION_ID = "connectionId";
    static final String CONTEXT_TENANT_ID = "tenantId";

    /** Hosts that must never be treated as a production base URL. */
    private static final String STAGING_HOST_MARKER = "pretrtest";
    private static final String MOCKIFY_HOST_MARKER = "mockify";

    public static MyntraCredentials parse(ObjectMapper mapper, String json) {
        if (json == null || json.isBlank()) {
            throw new MyntraException(
                    409, MyntraException.CREDENTIALS_INVALID, "Myntra credentials are not configured");
        }
        JsonNode root;
        try {
            root = mapper.readTree(json);
        } catch (JacksonException ex) {
            throw new MyntraException(
                    422, MyntraException.CREDENTIALS_INVALID, "Stored Myntra credentials are not valid JSON");
        }
        if (root == null || !root.isObject()) {
            throw new MyntraException(
                    422, MyntraException.CREDENTIALS_INVALID, "Myntra credentials must be a JSON object");
        }
        MyntraEnvironment environment = parseEnvironment(MyntraJson.text(root, "environment"));
        InventoryAvailableMode mode = parseMode(MyntraJson.text(root, "inventoryAvailableMode"));
        Integer sla = null;
        Long slaValue = MyntraJson.number(root, "processingSlaDefault");
        if (slaValue != null) {
            sla = (int) Math.max(0, Math.min(Integer.MAX_VALUE, slaValue));
        }
        Instant expiresAt = null;
        String expiresText = MyntraJson.text(root, "tokenExpiresAt");
        if (expiresText != null) {
            try {
                expiresAt = Instant.parse(expiresText);
            } catch (RuntimeException ex) {
                expiresAt = null;
            }
        }
        return new MyntraCredentials(
                uuid(MyntraJson.text(root, CONTEXT_CONNECTION_ID)),
                uuid(MyntraJson.text(root, CONTEXT_TENANT_ID)),
                MyntraJson.text(root, "merchantId"),
                MyntraJson.text(root, "secretKey"),
                environment,
                MyntraJson.text(root, "baseUrl"),
                MyntraJson.text(root, "mockifyBaseUrl"),
                MyntraJson.text(root, "productionBaseUrl"),
                root.path("productionBaseUrlConfigured").asBoolean(false),
                MyntraJson.text(root, "partnerStore"),
                MyntraJson.text(root, "mockingPartnerName"),
                MyntraJson.text(root, "accessToken"),
                MyntraJson.text(root, "refreshToken"),
                expiresAt,
                MyntraJson.text(root, "callbackApiKey"),
                mode,
                sla);
    }

    private static UUID uuid(String text) {
        if (text == null) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static MyntraEnvironment parseEnvironment(String text) {
        if (text == null) {
            return MyntraEnvironment.MOCKIFY;
        }
        try {
            return MyntraEnvironment.valueOf(text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new MyntraException(
                    422, MyntraException.CREDENTIALS_INVALID, "environment must be MOCKIFY or PRODUCTION");
        }
    }

    private static InventoryAvailableMode parseMode(String text) {
        if (text == null) {
            return InventoryAvailableMode.ON_HAND_MINUS_RESERVED;
        }
        try {
            return InventoryAvailableMode.valueOf(text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new MyntraException(
                    422,
                    MyntraException.CREDENTIALS_INVALID,
                    "inventoryAvailableMode must be ON_HAND_MINUS_RESERVED or ON_HAND");
        }
    }

    /** Serializes persisted fields only (context ids are not stored). */
    public ObjectNode toStoredJson(ObjectMapper mapper) {
        ObjectNode node = mapper.createObjectNode();
        putIfPresent(node, "merchantId", merchantId);
        putIfPresent(node, "secretKey", secretKey);
        node.put("environment", environment.name());
        putIfPresent(node, "baseUrl", baseUrl);
        putIfPresent(node, "mockifyBaseUrl", mockifyBaseUrl);
        putIfPresent(node, "productionBaseUrl", productionBaseUrl);
        node.put("productionBaseUrlConfigured", productionBaseUrlConfigured);
        putIfPresent(node, "partnerStore", partnerStore);
        putIfPresent(node, "mockingPartnerName", mockingPartnerName);
        putIfPresent(node, "accessToken", accessToken);
        putIfPresent(node, "refreshToken", refreshToken);
        if (tokenExpiresAt != null) {
            node.put("tokenExpiresAt", tokenExpiresAt.toString());
        }
        putIfPresent(node, "callbackApiKey", callbackApiKey);
        node.put("inventoryAvailableMode", inventoryAvailableMode.name());
        if (processingSlaDefault != null) {
            node.put("processingSlaDefault", processingSlaDefault);
        }
        return node;
    }

    private static void putIfPresent(ObjectNode node, String name, String value) {
        if (value != null && !value.isBlank()) {
            node.put(name, value);
        }
    }

    public String effectivePartnerStore() {
        return partnerStore == null || partnerStore.isBlank() ? DEFAULT_PARTNER_STORE : partnerStore;
    }

    public boolean isProduction() {
        return environment == MyntraEnvironment.PRODUCTION;
    }

    /** The mocking-partner-name test header is valid ONLY for MOCKIFY and only when a name is configured. */
    public boolean sendsMockingHeader() {
        return environment == MyntraEnvironment.MOCKIFY && mockingPartnerName != null && !mockingPartnerName.isBlank();
    }

    public int effectiveProcessingSla(int propertyDefault) {
        return processingSlaDefault != null ? processingSlaDefault : propertyDefault;
    }

    public void requireAuthSecrets() {
        if (merchantId == null || merchantId.isBlank()) {
            throw new MyntraException(
                    422, MyntraException.CREDENTIALS_INVALID, "merchantId is required to authenticate with Myntra");
        }
    }

    public void requireGenerationKey() {
        requireAuthSecrets();
        if (secretKey == null || secretKey.isBlank()) {
            throw new MyntraException(
                    422, MyntraException.CREDENTIALS_INVALID, "The Myntra partner API key is required to generate a token");
        }
    }

    /**
     * Base URL for partner (non-simulator) APIs.
     *
     * <ul>
     *   <li>MOCKIFY: {@code baseUrl}, else the configured staging URL (HTTP is accepted for staging).</li>
     *   <li>PRODUCTION: requires {@code productionBaseUrl}, or {@code baseUrl} together with
     *       {@code productionBaseUrlConfigured=true}. Must be HTTPS and must not be the staging/mockify host.
     *       Otherwise {@code PRODUCTION_CONFIGURATION_REQUIRED}.</li>
     * </ul>
     */
    public URI resolveBaseUri(MyntraProperties properties) {
        if (environment == MyntraEnvironment.PRODUCTION) {
            String candidate = null;
            if (productionBaseUrl != null && !productionBaseUrl.isBlank()) {
                candidate = productionBaseUrl;
            } else if (productionBaseUrlConfigured && baseUrl != null && !baseUrl.isBlank()) {
                candidate = baseUrl;
            }
            if (candidate == null) {
                throw MyntraException.productionConfigurationRequired(
                        "environment=PRODUCTION needs productionBaseUrl (or baseUrl with productionBaseUrlConfigured=true)");
            }
            URI uri = parseUri(candidate, "productionBaseUrl", properties);
            String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            if (!"https".equals(scheme)) {
                throw MyntraException.productionConfigurationRequired("PRODUCTION base URL must use HTTPS");
            }
            if (host.contains(STAGING_HOST_MARKER) || host.contains(MOCKIFY_HOST_MARKER)) {
                throw MyntraException.productionConfigurationRequired(
                        "PRODUCTION base URL points at a staging/mock host; configure the real production URL");
            }
            return uri;
        }
        String candidate = baseUrl != null && !baseUrl.isBlank() ? baseUrl : properties.getStagingBaseUrl();
        return parseUri(candidate, "baseUrl", properties);
    }

    /** Base URL for Mockify simulator endpoints. Refused outright for PRODUCTION. */
    public URI resolveSimulatorUri(MyntraProperties properties) {
        if (environment == MyntraEnvironment.PRODUCTION) {
            throw MyntraException.simulatorBlocked();
        }
        if (mockifyBaseUrl != null && !mockifyBaseUrl.isBlank()) {
            return parseUri(mockifyBaseUrl, "mockifyBaseUrl", properties);
        }
        return resolveBaseUri(properties);
    }

    private static URI parseUri(String raw, String field, MyntraProperties properties) {
        URI uri;
        try {
            uri = URI.create(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new MyntraException(422, MyntraException.CREDENTIALS_INVALID, field + " is not a valid URL");
        }
        String scheme = uri.getScheme();
        if (scheme == null
                || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                || uri.getHost() == null
                || uri.getUserInfo() != null) {
            throw new MyntraException(
                    422, MyntraException.CREDENTIALS_INVALID, field + " must be an absolute http(s) URL without user info");
        }
        if (!properties.getAllowedBaseUrlHosts().isEmpty()
                && properties.getAllowedBaseUrlHosts().stream()
                        .noneMatch(allowed -> allowed.equalsIgnoreCase(uri.getHost()))) {
            throw new MyntraException(
                    422, MyntraException.CREDENTIALS_INVALID, field + " host is not in kainazi.myntra.allowed-base-url-hosts");
        }
        return uri;
    }

    public MyntraCredentials withTokens(String newAccessToken, String newRefreshToken, Instant newExpiresAt) {
        return new MyntraCredentials(
                connectionId,
                tenantId,
                merchantId,
                secretKey,
                environment,
                baseUrl,
                mockifyBaseUrl,
                productionBaseUrl,
                productionBaseUrlConfigured,
                partnerStore,
                mockingPartnerName,
                newAccessToken,
                newRefreshToken,
                newExpiresAt,
                callbackApiKey,
                inventoryAvailableMode,
                processingSlaDefault);
    }

    public MyntraCredentials withContext(UUID newConnectionId, UUID newTenantId) {
        return new MyntraCredentials(
                newConnectionId,
                newTenantId,
                merchantId,
                secretKey,
                environment,
                baseUrl,
                mockifyBaseUrl,
                productionBaseUrl,
                productionBaseUrlConfigured,
                partnerStore,
                mockingPartnerName,
                accessToken,
                refreshToken,
                tokenExpiresAt,
                callbackApiKey,
                inventoryAvailableMode,
                processingSlaDefault);
    }

    /** Masked projection safe for API responses and logs. */
    public MaskedView masked() {
        return new MaskedView(
                merchantId,
                secretKey != null && !secretKey.isBlank(),
                mask(secretKey),
                environment,
                baseUrl,
                mockifyBaseUrl,
                productionBaseUrl,
                productionBaseUrlConfigured,
                effectivePartnerStore(),
                mockingPartnerName,
                accessToken != null && !accessToken.isBlank(),
                refreshToken != null && !refreshToken.isBlank(),
                tokenExpiresAt,
                callbackApiKey != null && !callbackApiKey.isBlank(),
                inventoryAvailableMode,
                processingSlaDefault);
    }

    public static String mask(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.length() <= 8 ? "****" : "****" + value.substring(value.length() - 2);
    }

    @Override
    public String toString() {
        return "MyntraCredentials[merchantId=" + merchantId + ", environment=" + environment + ", secrets=****]";
    }

    public record MaskedView(
            String merchantId,
            boolean secretKeyConfigured,
            String secretKeyMasked,
            MyntraEnvironment environment,
            String baseUrl,
            String mockifyBaseUrl,
            String productionBaseUrl,
            boolean productionBaseUrlConfigured,
            String partnerStore,
            String mockingPartnerName,
            boolean accessTokenPresent,
            boolean refreshTokenPresent,
            Instant tokenExpiresAt,
            boolean callbackApiKeyConfigured,
            InventoryAvailableMode inventoryAvailableMode,
            Integer processingSlaDefault) {
    }
}
