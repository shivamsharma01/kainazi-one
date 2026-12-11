package com.kainazi.one.shipping.provider;

import com.kainazi.one.shipping.CourierProviderCode;
import com.kainazi.one.web.ApiException;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class CourierProviderRegistry {

    private final Map<CourierProviderCode, CourierProvider> providers = new EnumMap<>(CourierProviderCode.class);

    public CourierProviderRegistry(List<CourierProvider> providerList) {
        for (CourierProvider provider : providerList) {
            providers.put(provider.code(), provider);
        }
    }

    public CourierProvider require(CourierProviderCode code) {
        CourierProvider provider = providers.get(code);
        if (provider == null) {
            throw new ApiException(400, "Unsupported courier provider: " + code);
        }
        return provider;
    }
}
