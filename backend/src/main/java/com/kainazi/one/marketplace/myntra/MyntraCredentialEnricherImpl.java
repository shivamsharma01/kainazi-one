package com.kainazi.one.marketplace.myntra;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.marketplace.MarketplaceCredentialEnricher;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Injects the (trusted) connection and tenant ids into decrypted Myntra credentials so the adapter can serialize
 * token refresh per connection and persist rotated tokens. Overrides any user-supplied values of those fields.
 */
@Component
public class MyntraCredentialEnricherImpl implements MarketplaceCredentialEnricher {

    private final ObjectMapper mapper;

    public MyntraCredentialEnricherImpl(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public boolean supports(ChannelConnection connection) {
        return connection.getChannelType() == ChannelType.MYNTRA;
    }

    @Override
    public String enrich(ChannelConnection connection, String decryptedCredentialsJson) {
        JsonNode root;
        try {
            root = mapper.readTree(decryptedCredentialsJson);
        } catch (RuntimeException ex) {
            return decryptedCredentialsJson;
        }
        if (root == null || !root.isObject()) {
            return decryptedCredentialsJson;
        }
        ObjectNode node = (ObjectNode) root;
        node.put(MyntraCredentials.CONTEXT_CONNECTION_ID, connection.getId().toString());
        node.put(MyntraCredentials.CONTEXT_TENANT_ID, connection.getTenantId().toString());
        return mapper.writeValueAsString(node);
    }
}
