package com.kainazi.one.marketplace.myntra;

import java.util.List;

/**
 * Machine-readable contract matrix of the Myntra PPMP V4 workbook, mirrored in docs/integrations/myntra-ppmp-v4.md.
 * Numbering follows the integration assignment (1-34; 19-24 are the six Mockify post-pack rows the workbook has).
 */
public final class MyntraContract {

    public enum Classification {
        /** Required for the partner integration. */
        CORE,
        /** Implemented but not part of the core scope. */
        OPTIONAL,
        /** Simulator only; refused for PRODUCTION connections. */
        MOCKIFY_ONLY,
        /** Workbook states it is not available; exposed as unavailable, never called. */
        NOT_AVAILABLE
    }

    public enum Shape {
        /** Request/response structure taken from a populated workbook sample. */
        VERIFIED,
        /** Only a placeholder or malformed sample exists; sent exactly as supplied, shape unconfirmed. */
        PLACEHOLDER,
        /** Workbook comments name some fields but no schema. */
        PARTIAL,
        /** Workbook response column is blank; parsed schema-agnostically. */
        UNVERIFIED,
        NOT_APPLICABLE
    }

    public record Entry(
            int number,
            String name,
            String method,
            String path,
            Classification classification,
            Shape requestShape,
            Shape responseShape,
            String route,
            String notes) {
    }

    private static final String R = "/api/marketplace/myntra/connections/{id}";

    public static final List<Entry> ENTRIES = List.of(
            e(1, "Generate token", "POST", "/authorization/generate_token", Classification.CORE, Shape.VERIFIED, Shape.UNVERIFIED,
                    "POST " + R + "/token/generate", "Token fields extracted best-effort (access_token/accessToken/token, refresh_token/refreshToken, expires_in/expiresIn)."),
            e(2, "Refresh token", "POST", "/authorization/refresh_token", Classification.CORE, Shape.VERIFIED, Shape.UNVERIFIED,
                    "POST " + R + "/token/refresh", "Falls back to generate_token when the refresh token is missing or rejected."),
            e(3, "Update inventory", "PUT", "/partner/v4/inventory/update", Classification.CORE, Shape.VERIFIED, Shape.UNVERIFIED,
                    "POST " + R + "/inventory/update", "Batched to <= 10 SKUs per call."),
            e(4, "Update inventory (async)", "PUT", "/partner/v4/inventory/async/update", Classification.CORE, Shape.VERIFIED, Shape.UNVERIFIED,
                    "POST " + R + "/inventory/update (async=true)", "Same body and batching as #3."),
            e(5, "Failed async inventory acknowledgement", "POST", "/failureinventory/update", Classification.CORE, Shape.PLACEHOLDER, Shape.UNVERIFIED,
                    "POST " + R + "/inventory/failure-ack", "Workbook body is {url, headers, method} with blank values."),
            e(6, "Search inventory", "POST", "/partner/v4/inventory/search", Classification.CORE, Shape.VERIFIED, Shape.UNVERIFIED,
                    "POST " + R + "/inventory/search", "Batched to <= 10 SKUs per call; per-batch bodies returned raw."),
            e(7, "Discount override", "PUT", "/partner/v4/discount/override", Classification.OPTIONAL, Shape.VERIFIED, Shape.UNVERIFIED,
                    "PUT " + R + "/discount/override", "Optional; implemented, not core."),
            e(8, "Update expiry", "PUT", "/partner/v4/expiry/update", Classification.OPTIONAL, Shape.VERIFIED, Shape.UNVERIFIED,
                    "PUT " + R + "/expiry/update", "Optional; implemented, not core."),
            e(9, "Create mock order", "POST", "/storefront/v4/mock/order", Classification.MOCKIFY_ONLY, Shape.VERIFIED, Shape.PARTIAL,
                    "POST " + R + "/simulator/orders", "Header ppmp:true. Comments verify sellerOrderId and partnerResponse exist in the response; nesting is unverified."),
            e(10, "Accept order", "PUT", "/partner/v4/order/{id}/accept", Classification.CORE, Shape.VERIFIED, Shape.UNVERIFIED,
                    "PUT " + R + "/orders/{sellerOrderId}/accept", "eventTime format yyyy-MM-dd HH:mm:ss; default zone is configurable."),
            e(11, "Reject order", "PUT", "/partner/v4/order/{id}/reject", Classification.CORE, Shape.VERIFIED, Shape.UNVERIFIED,
                    "PUT " + R + "/orders/{sellerOrderId}/reject", "Workbook sample eventTime '2022-02-09 17:30:0000' looks malformed; value is passed through as supplied."),
            e(12, "Ready to dispatch (Myntra or seller invoice)", "PUT", "/partner/v4/order/readyToDispatch", Classification.CORE, Shape.VERIFIED, Shape.UNVERIFIED,
                    "PUT " + R + "/orders/ready-to-dispatch", "Variant chosen from the lines: no invoice fields = Myntra invoice; invoice fields + taxEntries = seller invoice."),
            e(13, "Ready to ship", "PUT", "/partner/v4/trackingNumber/{tn}/readyToShip", Classification.CORE, Shape.VERIFIED, Shape.UNVERIFIED,
                    "PUT " + R + "/tracking-numbers/{trackingNumber}/ready-to-ship", "mocking-partner-name header only for MOCKIFY."),
            e(14, "Get order", "GET", "/partner/v4/order/{id}", Classification.CORE, Shape.NOT_APPLICABLE, Shape.UNVERIFIED,
                    "GET " + R + "/orders/{sellerOrderId}", "Response schema blank: returned raw, never mapped to an internal order."),
            e(15, "Get packet", "GET", "/partner/v4/packet/{packetId}", Classification.CORE, Shape.NOT_APPLICABLE, Shape.UNVERIFIED,
                    "GET " + R + "/packets/{packetId}", "Stores a packet reference with a field-name/digest summary only."),
            e(16, "Get invoice details", "GET", "/partner/v4/packet/{packetId}/getInvoiceDetails", Classification.CORE, Shape.NOT_APPLICABLE, Shape.UNVERIFIED,
                    "GET " + R + "/packets/{packetId}/invoice-details", ""),
            e(17, "Download invoice", "GET", "/partner/v4/packet/{packetId}/getDocument?type=invoice", Classification.CORE, Shape.NOT_APPLICABLE, Shape.UNVERIFIED,
                    "POST " + R + "/packets/{packetId}/documents/invoice", "Bytes stored via LabelStorage; content type taken from the response header."),
            e(18, "Download shipping label", "GET", "/partner/v4/packet/{packetId}/shippingLabel", Classification.CORE, Shape.NOT_APPLICABLE, Shape.UNVERIFIED,
                    "POST " + R + "/packets/{packetId}/documents/shipping-label", "Same storage as #17."),
            e(19, "Simulate shipped", "PUT", "/storefront/v4/mock/packet/{packetId}/shipped", Classification.MOCKIFY_ONLY, Shape.VERIFIED, Shape.UNVERIFIED,
                    "PUT " + R + "/simulator/packets/{packetId}/shipped", "orderLineIds is always []."),
            e(20, "Simulate delivered", "PUT", "/storefront/v4/mock/packet/{packetId}/delivered", Classification.MOCKIFY_ONLY, Shape.PLACEHOLDER, Shape.UNVERIFIED,
                    "PUT " + R + "/simulator/packets/{packetId}/delivered", "Workbook sample lacks the outer braces; structure taken from #19. orderLineIds is always []."),
            e(21, "Simulate lost", "PUT", "/storefront/v4/mock/packet/{packetId}/lost", Classification.MOCKIFY_ONLY, Shape.PLACEHOLDER, Shape.UNVERIFIED,
                    "PUT " + R + "/simulator/packets/{packetId}/lost", "Same as #20."),
            e(22, "Simulate customer item cancellation", "PUT", "/storefront/v4/mock/order/{id}/itemCancellation", Classification.MOCKIFY_ONLY, Shape.VERIFIED, Shape.UNVERIFIED,
                    "PUT " + R + "/simulator/orders/{sellerOrderId}/item-cancellation", "orderLineIds required."),
            e(23, "Simulate on hold", "PUT", "/storefront/v4/mock/order/{id}/onhold", Classification.MOCKIFY_ONLY, Shape.PLACEHOLDER, Shape.UNVERIFIED,
                    "PUT " + R + "/simulator/orders/{sellerOrderId}/onhold", "Sample lacks outer braces; orderLineIds default []."),
            e(24, "Simulate unhold", "PUT", "/storefront/v4/mock/order/{id}/unhold", Classification.MOCKIFY_ONLY, Shape.PLACEHOLDER, Shape.UNVERIFIED,
                    "PUT " + R + "/simulator/orders/{sellerOrderId}/unhold", "Workbook body is the flat blank {url, headers, method}; sent as supplied."),
            e(27, "Assignment update", "PUT", "/storefront/v4/mock/order/{id}/assignmentUpdate", Classification.NOT_AVAILABLE, Shape.NOT_APPLICABLE, Shape.NOT_APPLICABLE,
                    "PUT " + R + "/simulator/orders/{sellerOrderId}/assignment-update", "Workbook: 'Not available currently'. Always answers 501 MYNTRA_CAPABILITY_UNAVAILABLE and never calls Myntra."),
            e(28, "Simulate courier return / RTO", "POST", "/storefront/v4/mock/return/cou_{packetId}", Classification.MOCKIFY_ONLY, Shape.PLACEHOLDER, Shape.UNVERIFIED,
                    "POST " + R + "/simulator/returns/rto/{packetId}", "Flat blank {url, headers, method} body."),
            e(29, "Simulate customer return / RTV", "POST", "/storefront/v4/mock/return/", Classification.MOCKIFY_ONLY, Shape.VERIFIED, Shape.UNVERIFIED,
                    "POST " + R + "/simulator/returns/rtv", "Body {endpoint, sellerOrderId, orderLineId}."),
            e(30, "RTO update returns", "PUT", "/storefront/v4/mock/return/cou_{packetId}/update", Classification.MOCKIFY_ONLY, Shape.PLACEHOLDER, Shape.UNVERIFIED,
                    "PUT " + R + "/simulator/returns/rto/{packetId}/update", "Flat blank body."),
            e(31, "RTV update returns", "PUT", "/storefront/v4/mock/return/cus_{returnId}/update", Classification.MOCKIFY_ONLY, Shape.PLACEHOLDER, Shape.UNVERIFIED,
                    "PUT " + R + "/simulator/returns/rtv/{returnId}/update", "Flat blank body."),
            e(32, "Seller cancel items", "PUT", "/partner/v4/order/{id}/cancelItems", Classification.CORE, Shape.VERIFIED, Shape.UNVERIFIED,
                    "PUT " + R + "/orders/{sellerOrderId}/cancel-items", ""),
            e(33, "Add/update SKU", "PUT", "/sku", Classification.CORE, Shape.VERIFIED, Shape.UNVERIFIED,
                    "PUT " + R + "/catalog/skus", ""),
            e(34, "Add/update warehouse", "PUT", "/warehouse", Classification.CORE, Shape.VERIFIED, Shape.UNVERIFIED,
                    "PUT " + R + "/catalog/warehouses", ""));

    private MyntraContract() {
    }

    private static Entry e(
            int number,
            String name,
            String method,
            String path,
            Classification classification,
            Shape request,
            Shape response,
            String route,
            String notes) {
        return new Entry(number, name, method, path, classification, request, response, route, notes);
    }
}
