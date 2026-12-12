package com.kainazi.one.marketplace;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "kainazi.marketplace.mock")
public class MarketplaceMockProperties {

    private boolean enabled = false;

    private int maxSeededOrders = 1000;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getMaxSeededOrders() {
        return maxSeededOrders;
    }

    public void setMaxSeededOrders(int maxSeededOrders) {
        this.maxSeededOrders = maxSeededOrders;
    }
}
