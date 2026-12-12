package com.kainazi.one.marketplace.myntra;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * SSRF guard for Myntra connection base URLs. Validates host allowlists and resolved destination IPs.
 * DNS is resolved at validation time; {@link MyntraHttpTransport} re-checks before each request to
 * reduce DNS-rebinding risk. Exception messages never include resolved internal addresses.
 */
public final class MyntraUrlSafety {

    private MyntraUrlSafety() {
    }

    public static void validate(URI uri, String field, MyntraProperties properties) {
        if (uri == null || uri.getHost() == null) {
            throw new MyntraException(422, MyntraException.CREDENTIALS_INVALID, field + " must be an absolute http(s) URL");
        }
        String scheme = uri.getScheme();
        if (scheme == null
                || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                || uri.getUserInfo() != null) {
            throw new MyntraException(
                    422,
                    MyntraException.CREDENTIALS_INVALID,
                    field + " must be an absolute http(s) URL without user info");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        List<String> allowed = normalizedAllowlist(properties.getAllowedBaseUrlHosts());
        if (!allowed.isEmpty() && allowed.stream().noneMatch(host::equals)) {
            throw new MyntraException(
                    422, MyntraException.CREDENTIALS_INVALID, field + " host is not in kainazi.myntra.allowed-base-url-hosts");
        }

        List<InetAddress> addresses = resolve(host, field);
        for (InetAddress address : addresses) {
            if (isProhibitedDestination(address)) {
                if (properties.isAllowLocalDestinations() && !allowed.isEmpty() && allowed.contains(host)) {
                    // Explicitly allowlisted test host may resolve to loopback/private in controlled environments.
                    continue;
                }
                if (properties.isAllowLocalDestinations() && allowed.isEmpty()) {
                    // Local/test with open allowlist: still reject unless the host itself is loopback/localhost.
                    if (isLocalHostname(host)) {
                        continue;
                    }
                }
                throw new MyntraException(
                        422,
                        MyntraException.CREDENTIALS_INVALID,
                        field + " resolves to a prohibited destination address");
            }
        }
    }

    /** Re-check immediately before an outbound call (mitigates DNS rebinding between config and request). */
    public static void validateBeforeRequest(URI uri, MyntraProperties properties) {
        validate(uri, "request URL", properties);
    }

    static boolean isProhibitedDestination(InetAddress address) {
        return address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()
                || isUniqueLocalIpv6(address)
                || isCarrierGradeNat(address);
    }

    private static boolean isUniqueLocalIpv6(InetAddress address) {
        byte[] raw = address.getAddress();
        // fc00::/7
        return raw.length == 16 && (raw[0] & 0xfe) == 0xfc;
    }

    private static boolean isCarrierGradeNat(InetAddress address) {
        byte[] raw = address.getAddress();
        // 100.64.0.0/10
        return raw.length == 4 && (raw[0] & 0xff) == 100 && ((raw[1] & 0xc0) == 0x40);
    }

    private static boolean isLocalHostname(String host) {
        return "localhost".equalsIgnoreCase(host)
                || "127.0.0.1".equals(host)
                || "::1".equals(host)
                || host.endsWith(".localhost");
    }

    private static List<String> normalizedAllowlist(List<String> hosts) {
        List<String> out = new ArrayList<>();
        if (hosts == null) {
            return out;
        }
        for (String host : hosts) {
            if (host != null && !host.isBlank()) {
                out.add(host.trim().toLowerCase(Locale.ROOT));
            }
        }
        return out;
    }

    private static List<InetAddress> resolve(String host, String field) {
        try {
            InetAddress[] resolved = InetAddress.getAllByName(host);
            if (resolved == null || resolved.length == 0) {
                throw new MyntraException(
                        422, MyntraException.CREDENTIALS_INVALID, field + " host could not be resolved");
            }
            return List.of(resolved);
        } catch (UnknownHostException ex) {
            throw new MyntraException(
                    422, MyntraException.CREDENTIALS_INVALID, field + " host could not be resolved");
        }
    }
}
