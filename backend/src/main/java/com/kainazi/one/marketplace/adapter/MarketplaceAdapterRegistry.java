package com.kainazi.one.marketplace.adapter;

import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.web.ApiException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class MarketplaceAdapterRegistry {

    private final Map<ChannelType, MarketplaceAdapter> adapters = new EnumMap<>(ChannelType.class);

    public MarketplaceAdapterRegistry(List<MarketplaceAdapter> adapterList) {
        for (MarketplaceAdapter adapter : adapterList) {
            adapters.put(adapter.marketplaceCode(), adapter);
        }
    }

    public MarketplaceAdapter require(ChannelType code) {
        MarketplaceAdapter adapter = adapters.get(code);
        if (adapter == null) {
            throw new ApiException(400, "Unsupported marketplace adapter: " + code);
        }
        return adapter;
    }
}
