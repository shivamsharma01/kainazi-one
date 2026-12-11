package com.kainazi.one.marketplace.myntra;

import com.kainazi.one.marketplace.SyncStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/** Request/response shapes for {@code /api/marketplace/myntra}. Request structures mirror the workbook. */
public final class MyntraDtos {

    private MyntraDtos() {
    }

    // ----- credentials ---------------------------------------------------------------------------------

    /** Null fields keep the previously stored value (so the API key need not be re-sent). Tokens are reset. */
    public record UpsertCredentialsRequest(
            @NotBlank @Size(max = 120) String merchantId,
            @Size(max = 300) String secretKey,
            MyntraEnvironment environment,
            @Size(max = 300) String baseUrl,
            @Size(max = 300) String mockifyBaseUrl,
            @Size(max = 300) String productionBaseUrl,
            Boolean productionBaseUrlConfigured,
            @Size(max = 120) String partnerStore,
            @Size(max = 120) String mockingPartnerName,
            @Size(max = 300) String callbackApiKey,
            InventoryAvailableMode inventoryAvailableMode,
            Integer processingSlaDefault) {
    }

    // ----- shared ---------------------------------------------------------------------------------------

    /** {@code endpoint} object of Mockify simulator calls: where Mockify should push its event. */
    public record Endpoint(@NotBlank String url, Map<String, String> headers, @NotBlank String method) {
    }

    /** Result of a Myntra call. {@code body}/{@code rawText}: upstream response, parsed leniently. */
    public record CallResult(
            UUID syncOperationId,
            SyncStatus syncStatus,
            Integer httpStatus,
            JsonNode body,
            String rawText,
            List<String> notes) {
    }

    // ----- inventory / catalog -------------------------------------------------------------------------

    /** {@code quantity} null: derived from internal stock using the connection's inventoryAvailableMode. */
    public record InventoryItem(
            @NotBlank @Size(max = 120) String sku,
            @NotBlank @Size(max = 120) String storeCode,
            Integer quantity,
            Integer processingSla) {
    }

    public record InventoryUpdateRequest(
            @NotEmpty @Size(max = 500) List<@Valid InventoryItem> items,
            Boolean async,
            @Size(max = 160) String idempotencyKey) {
    }

    public record InventorySearchRequest(@NotEmpty @Size(max = 500) List<@NotBlank String> skus) {
    }

    public record DiscountEntry(@NotBlank String sku, @NotNull BigDecimal discount) {
    }

    public record DiscountOverrideRequest(
            @NotBlank String startDate,
            @NotBlank String endDate,
            @NotBlank String discountType,
            @NotEmpty List<@Valid DiscountEntry> discountEntries,
            @Size(max = 160) String idempotencyKey) {
    }

    public record ExpiryEntry(@NotBlank String sku, @NotBlank String expiryDate) {
    }

    public record ExpiryUpdateRequest(
            @NotEmpty List<@Valid ExpiryEntry> entries, @Size(max = 160) String idempotencyKey) {
    }

    public record SkuPrice(@NotBlank String sku, @NotNull BigDecimal price) {
    }

    public record SkuPriceRequest(
            @NotEmpty @Size(max = 500) List<@Valid SkuPrice> items, @Size(max = 160) String idempotencyKey) {
    }

    public record WarehouseSkus(@NotBlank String warehouseName, @NotEmpty List<@NotBlank String> skus) {
    }

    public record WarehouseSkusRequest(
            @NotEmpty List<@Valid WarehouseSkus> items, @Size(max = 160) String idempotencyKey) {
    }

    // ----- order lifecycle ------------------------------------------------------------------------------

    /** {@code eventTime} null: current time formatted yyyy-MM-dd HH:mm:ss in kainazi.myntra.event-time-zone. */
    public record AcceptOrderRequest(
            String eventTime, @NotBlank String warehouse, @NotEmpty List<@NotBlank String> orderLineIds) {
    }

    public record RejectLine(
            @NotBlank String orderLineId, @NotNull Integer rejectionReasonId, Map<String, String> imgUrl) {
    }

    public record RejectOrderRequest(
            String eventTime, @NotBlank String warehouse, @NotEmpty List<@Valid RejectLine> orderLines) {
    }

    public record TaxEntry(
            @NotNull BigDecimal taxRate,
            @NotBlank String taxType,
            @NotNull BigDecimal unitTaxAmount,
            @NotNull BigDecimal unitTaxableAmount) {
    }

    /**
     * Line of a ready-to-dispatch call. Leave all invoice fields null for the "Myntra generated invoice"
     * variant; provide all of them for the "seller generated invoice" variant. Mixed lines are rejected.
     */
    public record ReadyToDispatchLine(
            @NotBlank String sellerOrderId,
            @NotBlank String orderLineId,
            String invoiceNumber,
            String invoiceDate,
            BigDecimal unitTotalAmount,
            List<@Valid TaxEntry> taxEntries) {
    }

    public record ReadyToDispatchRequest(
            @NotBlank String warehouse, @NotEmpty List<@Valid ReadyToDispatchLine> orderLines) {
    }

    public record CancelLine(@NotBlank String orderLineId, String comment) {
    }

    public record CancelItemsRequest(@NotEmpty List<@Valid CancelLine> items) {
    }

    // ----- links, packets, documents --------------------------------------------------------------------

    public record LinkOrderRequest(@NotNull UUID orderId) {
    }

    public record OrderLinkResponse(
            UUID id,
            UUID channelConnectionId,
            UUID orderId,
            String sellerOrderId,
            Instant createdAt) {
    }

    public record RegisterPacketRequest(
            @NotBlank @Size(max = 120) String packetId,
            @Size(max = 120) String trackingNumber,
            UUID orderId) {
    }

    public record PacketRefResponse(
            UUID id,
            UUID channelConnectionId,
            UUID orderId,
            String packetId,
            String trackingNumber,
            String status,
            String rawSummary,
            Instant updatedAt) {
    }

    public record DocumentResponse(
            UUID id,
            UUID channelConnectionId,
            String packetId,
            String docType,
            String contentType,
            long byteSize,
            String checksum,
            Instant createdAt) {
    }

    public record DocumentFetchResponse(CallResult call, DocumentResponse document) {
    }

    // ----- Mockify simulator ----------------------------------------------------------------------------

    /** Optional {@code internalOrderId}: links the returned sellerOrderId to an existing internal order. */
    public record MockOrderRequest(
            @NotNull @Valid Endpoint endpoint,
            Integer processingTime,
            @NotEmpty List<@NotBlank String> skus,
            @NotBlank String warehouse,
            UUID internalOrderId,
            @Size(max = 160) String idempotencyKey) {
    }

    /** shipped / delivered / lost: orderLineIds is always sent as [] (workbook requirement). */
    public record SimulatorPacketRequest(@NotNull @Valid Endpoint endpoint, @Size(max = 160) String idempotencyKey) {
    }

    /** itemCancellation requires lines; onhold sends them as given (default []). */
    public record SimulatorOrderLinesRequest(
            @NotNull @Valid Endpoint endpoint, List<String> orderLineIds, @Size(max = 160) String idempotencyKey) {
    }

    /** Flat {url, headers, method} body used by unhold / RTO / return-update placeholders in the workbook. */
    public record SimulatorFlatRequest(String url, Map<String, String> headers, String method, @Size(max = 160) String idempotencyKey) {
    }

    public record ReturnSimulatorRequest(
            @NotNull @Valid Endpoint endpoint,
            @NotBlank String sellerOrderId,
            @NotBlank String orderLineId,
            @Size(max = 160) String idempotencyKey) {
    }

    // ----- contract / callbacks ------------------------------------------------------------------------

    public record CallbackAck(UUID eventId, String status) {
    }
}
