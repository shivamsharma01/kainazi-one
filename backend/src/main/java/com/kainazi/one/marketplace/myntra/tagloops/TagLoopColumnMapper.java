package com.kainazi.one.marketplace.myntra.tagloops;

import com.kainazi.one.web.ApiException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Explicit header → role mapping for Export Pack Log and Bulk Order Tag Loops workbooks. */
public final class TagLoopColumnMapper {

    public enum Role {
        PACK_LOG_ID,
        SKU_CODE,
        TAG_LOOP
    }

    private static final Map<Role, Set<String>> ALIASES = Map.of(
            Role.PACK_LOG_ID,
            Set.of(
                    "packlogid",
                    "packlog",
                    "pack_log_id",
                    "pack_log",
                    "pack log id",
                    "pack log",
                    "packet log id",
                    "packetlogid"),
            Role.SKU_CODE,
            Set.of(
                    "skucode",
                    "sku",
                    "sku_code",
                    "sku code",
                    "listingsku",
                    "listing sku",
                    "listing_sku",
                    "sellersku",
                    "seller sku"),
            Role.TAG_LOOP,
            Set.of(
                    "tagloop",
                    "tag_loop",
                    "tag loop",
                    "tag loop number",
                    "tag loop no",
                    "barcode",
                    "tag number",
                    "tag no",
                    "tagno"));

    private TagLoopColumnMapper() {
    }

    public static String compact(String header) {
        if (header == null) {
            return "";
        }
        return header.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "");
    }

    public static Role resolveRole(String header) {
        String compact = compact(header);
        if (compact.isEmpty()) {
            return null;
        }
        for (Map.Entry<Role, Set<String>> entry : ALIASES.entrySet()) {
            for (String alias : entry.getValue()) {
                if (compact(alias).equals(compact)) {
                    return entry.getKey();
                }
            }
        }
        return null;
    }

    public record ColumnLayout(
            int headerRowIndex,
            int packLogCol,
            int skuCol,
            Integer tagLoopCol,
            List<String> headers,
            String fingerprint) {
    }

    public static ColumnLayout requireSourceLayout(List<String> headers, int headerRowIndex) {
        Map<Role, Integer> found = findRoles(headers);
        Integer pack = found.get(Role.PACK_LOG_ID);
        Integer sku = found.get(Role.SKU_CODE);
        if (pack == null || sku == null) {
            throw new ApiException(
                    400,
                    "Export Pack Log must include Pack Log ID and SKU Code columns (or recognized aliases)");
        }
        return new ColumnLayout(
                headerRowIndex, pack, sku, found.get(Role.TAG_LOOP), List.copyOf(headers), fingerprint(headers));
    }

    public static ColumnLayout requireTemplateLayout(List<String> headers, int headerRowIndex) {
        Map<Role, Integer> found = findRoles(headers);
        Integer pack = found.get(Role.PACK_LOG_ID);
        Integer sku = found.get(Role.SKU_CODE);
        Integer tag = found.get(Role.TAG_LOOP);
        if (pack == null || sku == null || tag == null) {
            throw new ApiException(
                    400,
                    "Bulk Order Tag Loops template must include Pack Log ID, SKU Code, and Tag Loop columns");
        }
        return new ColumnLayout(headerRowIndex, pack, sku, tag, List.copyOf(headers), fingerprint(headers));
    }

    public static String fingerprint(List<String> headers) {
        List<String> parts = new ArrayList<>();
        for (String h : headers) {
            parts.add(compact(h));
        }
        return String.join("|", parts);
    }

    private static Map<Role, Integer> findRoles(List<String> headers) {
        Map<Role, Integer> found = new LinkedHashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            Role role = resolveRole(headers.get(i));
            if (role != null && !found.containsKey(role)) {
                found.put(role, i);
            }
        }
        return found;
    }
}
