package com.kainazi.one.marketplace.myntra;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Only place that touches the network. java.net.http.HttpClient, no redirects (credentials in headers must never
 * follow a redirect), rate limited per key, response size bounded.
 */
@Component
public class MyntraHttpTransport {

    private final HttpClient client;
    private final MyntraRateLimiter limiter;
    private final MyntraProperties properties;

    @Autowired
    public MyntraHttpTransport(MyntraProperties properties, MyntraRateLimiter limiter) {
        this.properties = properties;
        this.limiter = limiter;
        this.client = HttpClient.newBuilder()
                .connectTimeout(properties.getConnectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public MyntraResponse send(String rateKey, MyntraRequest request) {
        long waitNanos = limiter.reserve(rateKey);
        if (waitNanos > properties.getRateLimitMaxWait().toNanos()) {
            limiter.cancelLast(rateKey);
            throw new MyntraException(
                    429,
                    MyntraException.RATE_LIMITED,
                    "Local Myntra rate limit of " + properties.getRateLimitPerMinute() + " requests/minute reached; retry later");
        }
        if (waitNanos > 0) {
            try {
                TimeUnit.NANOSECONDS.sleep(waitNanos);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new MyntraException(503, MyntraException.UNREACHABLE, "Interrupted while waiting for rate limit");
            }
        }
        try {
            // Re-validate destination immediately before dial to reduce DNS-rebinding risk.
            MyntraUrlSafety.validateBeforeRequest(request.uri(), properties);
            HttpResponse<InputStream> response = client.send(
                    request.toHttpRequest(properties.getReadTimeout()), HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = response.body()) {
                byte[] bytes = readBounded(in, properties.getMaxResponseBytes());
                return new MyntraResponse(
                        response.statusCode(),
                        bytes,
                        response.headers().firstValue("Content-Type").orElse(null));
            }
        } catch (MyntraException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new MyntraException(503, MyntraException.UNREACHABLE, "Interrupted while calling Myntra");
        } catch (IOException ex) {
            // Message intentionally excludes URL/headers and any internal response body.
            throw new MyntraException(
                    502, MyntraException.UNREACHABLE, "Could not reach Myntra (" + ex.getClass().getSimpleName() + ")");
        }
    }

    private static byte[] readBounded(InputStream in, int max) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > max) {
                throw new MyntraException(
                        502, MyntraException.UPSTREAM_ERROR, "Myntra response exceeded " + max + " bytes");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
