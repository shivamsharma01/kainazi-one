package com.kainazi.one.marketplace.adapter;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.marketplace.MarketplaceCredentialEnricher;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Injects trusted tenant/connection ids into MOCK credentials after decryption so seeded data can be
 * scoped without changing the MarketplaceAdapter method signatures.
 */
@Component
public class MockCredentialEnricher implements MarketplaceCredentialEnricher {

    private final ObjectMapper mapper;

    public MockCredentialEnricher(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public boolean supports(ChannelConnection connection) {
        return connection.getChannelType() == ChannelType.MOCK;
    }

    @Override
    public String enrich(ChannelConnection connection, String decryptedCredentialsJson) {
        try {
            JsonNode root = mapper.readTree(decryptedCredentialsJson);
            if (root == null || !root.isObject()) {
                return decryptedCredentialsJson;
            }
            ObjectNode object = (ObjectNode) root;
            object.put(MockMarketplaceAdapter.CONTEXT_CONNECTION_ID, connection.getId().toString());
            object.put(MockMarketplaceAdapter.CONTEXT_TENANT_ID, connection.getTenantId().toString());
            return mapper.writeValueAsString(object);
        } catch (Exception ex) {
            return decryptedCredentialsJson;
        }
    }
}
