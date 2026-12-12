package com.kainazi.one.marketplace.myntra;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code kainazi.myntra.*}. Defaults are safe for local/staging; nothing here is a secret. */
@ConfigurationProperties(prefix = "kainazi.myntra")
public class MyntraProperties {

    /** Hard upper bound from the integration assignment: at most 10 SKUs per inventory call. */
    public static final int MAX_INVENTORY_BATCH = 10;

    /** Staging host from the workbook (plain HTTP). Only valid for MOCKIFY connections. */
    public static final String STAGING_BASE_URL = "http://pretrtest-neo.myntapi.com";

    private Duration connectTimeout = Duration.ofSeconds(5);
    private Duration readTimeout = Duration.ofSeconds(30);
    private int rateLimitPerMinute = 100;
    private Duration rateLimitMaxWait = Duration.ofSeconds(5);
    private int inventoryBatchSize = MAX_INVENTORY_BATCH;
    private Duration tokenRefreshSkew = Duration.ofSeconds(60);
    private int defaultProcessingSla = 3;
    private String stagingBaseUrl = STAGING_BASE_URL;
    private String eventTimeZone = "Asia/Kolkata";
    private int maxResponseBytes = 10 * 1024 * 1024;
    private int maxCallbackBytes = 1024 * 1024;
    private List<String> allowedBaseUrlHosts = new ArrayList<>();
    /**
     * When true, allowlisted (or localhost) destinations may resolve to loopback/private addresses.
     * Must remain false outside local/test profiles.
     */
    private boolean allowLocalDestinations = false;

    public Duration getConnectTimeout() {
        return connectTimeout;
    }

    public void setConnectTimeout(Duration connectTimeout) {
        this.connectTimeout = connectTimeout;
    }

    public Duration getReadTimeout() {
        return readTimeout;
    }

    public void setReadTimeout(Duration readTimeout) {
        this.readTimeout = readTimeout;
    }

    public int getRateLimitPerMinute() {
        return rateLimitPerMinute;
    }

    public void setRateLimitPerMinute(int rateLimitPerMinute) {
        this.rateLimitPerMinute = rateLimitPerMinute;
    }

    public Duration getRateLimitMaxWait() {
        return rateLimitMaxWait;
    }

    public void setRateLimitMaxWait(Duration rateLimitMaxWait) {
        this.rateLimitMaxWait = rateLimitMaxWait;
    }

    public int getInventoryBatchSize() {
        return inventoryBatchSize;
    }

    public void setInventoryBatchSize(int inventoryBatchSize) {
        this.inventoryBatchSize = inventoryBatchSize;
    }

    /** Effective batch size: configured value clamped to 1..{@value #MAX_INVENTORY_BATCH}. */
    public int effectiveInventoryBatchSize() {
        return Math.max(1, Math.min(MAX_INVENTORY_BATCH, inventoryBatchSize));
    }

    public Duration getTokenRefreshSkew() {
        return tokenRefreshSkew;
    }

    public void setTokenRefreshSkew(Duration tokenRefreshSkew) {
        this.tokenRefreshSkew = tokenRefreshSkew;
    }

    public int getDefaultProcessingSla() {
        return defaultProcessingSla;
    }

    public void setDefaultProcessingSla(int defaultProcessingSla) {
        this.defaultProcessingSla = defaultProcessingSla;
    }

    public String getStagingBaseUrl() {
        return stagingBaseUrl;
    }

    public void setStagingBaseUrl(String stagingBaseUrl) {
        this.stagingBaseUrl = stagingBaseUrl;
    }

    public String getEventTimeZone() {
        return eventTimeZone;
    }

    public void setEventTimeZone(String eventTimeZone) {
        this.eventTimeZone = eventTimeZone;
    }

    public int getMaxResponseBytes() {
        return maxResponseBytes;
    }

    public void setMaxResponseBytes(int maxResponseBytes) {
        this.maxResponseBytes = maxResponseBytes;
    }

    public int getMaxCallbackBytes() {
        return maxCallbackBytes;
    }

    public void setMaxCallbackBytes(int maxCallbackBytes) {
        this.maxCallbackBytes = maxCallbackBytes;
    }

    public List<String> getAllowedBaseUrlHosts() {
        return allowedBaseUrlHosts;
    }

    public void setAllowedBaseUrlHosts(List<String> allowedBaseUrlHosts) {
        this.allowedBaseUrlHosts = allowedBaseUrlHosts == null ? new ArrayList<>() : allowedBaseUrlHosts;
    }

    public boolean isAllowLocalDestinations() {
        return allowLocalDestinations;
    }

    public void setAllowLocalDestinations(boolean allowLocalDestinations) {
        this.allowLocalDestinations = allowLocalDestinations;
    }
}
