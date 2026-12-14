package com.kainazi.one.shipping;

import com.kainazi.one.crypto.CredentialCipher;
import com.kainazi.one.shipping.provider.CourierProviderRegistry;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CourierConfigService {

    private final CourierConfigurationRepository configs;
    private final CredentialCipher cipher;
    private final CourierProviderRegistry providers;

    public CourierConfigService(
            CourierConfigurationRepository configs,
            CredentialCipher cipher,
            CourierProviderRegistry providers) {
        this.configs = configs;
        this.cipher = cipher;
        this.providers = providers;
    }

    @Transactional(readOnly = true)
    public List<ShippingDtos.CourierConfigResponse> list() {
        return configs.findByTenantIdOrderByCreatedAtDesc(TenantContext.tenantId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ShippingDtos.CourierConfigResponse get(UUID id) {
        return toResponse(require(id));
    }

    @Transactional(readOnly = true)
    public CourierConfiguration requireActive(UUID id) {
        CourierConfiguration config = require(id);
        if (config.getStatus() != CourierConfigStatus.ACTIVE) {
            throw new ApiException(409, "Courier configuration is inactive");
        }
        return config;
    }

    @Transactional(readOnly = true)
    public String decryptCredentials(CourierConfiguration config) {
        return cipher.decrypt(config.getCredentialsCiphertext());
    }

    @Transactional
    public ShippingDtos.CourierConfigResponse create(ShippingDtos.CreateCourierConfigRequest request) {
        providers.require(request.providerCode());
        if (configs.existsByTenantIdAndProviderCodeAndEnvironment(
                TenantContext.tenantId(), request.providerCode(), request.environment())) {
            throw new ApiException(409, "Courier configuration already exists for that provider and environment");
        }
        Instant now = Instant.now();
        String caps = writeCapabilities(request.capabilities(), request.providerCode());
        String ciphertext = null;
        boolean configured = false;
        if (request.credentialsJson() != null && !request.credentialsJson().isBlank()) {
            ciphertext = cipher.encrypt(request.credentialsJson().trim());
            configured = true;
        }
        CourierConfiguration saved = configs.save(new CourierConfiguration(
                UUID.randomUUID(),
                TenantContext.tenantId(),
                request.providerCode(),
                request.displayName().trim(),
                CourierConfigStatus.ACTIVE,
                request.environment(),
                caps,
                ciphertext,
                configured,
                TenantContext.userId(),
                now));
        return toResponse(saved);
    }

    @Transactional
    public ShippingDtos.CourierConfigResponse update(UUID id, ShippingDtos.UpdateCourierConfigRequest request) {
        CourierConfiguration config = require(id);
        providers.require(config.getProviderCode());
        String caps = writeCapabilities(request.capabilities(), config.getProviderCode());
        String ciphertext = null;
        boolean configured = config.isCredentialsConfigured();
        if (request.credentialsJson() != null && !request.credentialsJson().isBlank()) {
            ciphertext = cipher.encrypt(request.credentialsJson().trim());
            configured = true;
        }
        config.update(
                request.displayName().trim(),
                request.status(),
                request.environment(),
                caps,
                ciphertext,
                configured,
                Instant.now());
        return toResponse(configs.save(config));
    }

    @Transactional
    public ShippingDtos.CourierConfigResponse deactivate(UUID id) {
        CourierConfiguration config = require(id);
        config.deactivate(Instant.now());
        return toResponse(configs.save(config));
    }

    private CourierConfiguration require(UUID id) {
        return configs.findByIdAndTenantId(id, TenantContext.tenantId())
                .orElseThrow(() -> new ApiException(404, "Courier configuration not found"));
    }

    private String writeCapabilities(Set<CourierCapability> requested, CourierProviderCode code) {
        Set<CourierCapability> supported = providers.require(code).capabilities();
        Set<CourierCapability> caps = requested == null || requested.isEmpty()
                ? EnumSet.copyOf(supported)
                : EnumSet.copyOf(requested);
        if (!supported.containsAll(caps)) {
            throw new ApiException(400, "Capability not supported by provider " + code);
        }
        return caps.stream().map(Enum::name).sorted().collect(Collectors.joining(","));
    }

    private Set<CourierCapability> readCapabilities(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        EnumSet<CourierCapability> caps = EnumSet.noneOf(CourierCapability.class);
        for (String part : raw.split(",")) {
            String token = part.trim().toUpperCase(Locale.ROOT);
            if (token.isEmpty()) {
                continue;
            }
            try {
                caps.add(CourierCapability.valueOf(token));
            } catch (IllegalArgumentException ignored) {
                // Ignore unknown capability tokens from older rows.
            }
        }
        return caps;
    }

    private ShippingDtos.CourierConfigResponse toResponse(CourierConfiguration config) {
        return new ShippingDtos.CourierConfigResponse(
                config.getId(),
                config.getProviderCode(),
                config.getDisplayName(),
                config.getStatus(),
                config.getEnvironment(),
                readCapabilities(config.getCapabilitiesJson()),
                config.isCredentialsConfigured(),
                config.getCreatedAt(),
                config.getUpdatedAt());
    }
}
