package com.kainazi.one.marketplace.myntra;

import com.kainazi.one.channel.ChannelDtos;
import com.kainazi.one.marketplace.myntra.MyntraDtos.AcceptOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.CallResult;
import com.kainazi.one.marketplace.myntra.MyntraDtos.CancelItemsRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.DiscountOverrideRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ExpiryUpdateRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.InventorySearchRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.InventoryUpdateRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.LinkOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.MockOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ReadyToDispatchRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.RegisterPacketRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.RejectOrderRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.ReturnSimulatorRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.SimulatorFlatRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.SimulatorOrderLinesRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.SimulatorPacketRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.SkuPriceRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.UpsertCredentialsRequest;
import com.kainazi.one.marketplace.myntra.MyntraDtos.WarehouseSkusRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Myntra PPMP V4 operations. All paths are tenant scoped through the owned channel connection. */
@RestController
@RequestMapping("/api/marketplace/myntra")
public class MyntraController {

    private static final Set<String> INLINE_SAFE_TYPES = Set.of("application/pdf", "image/png", "image/jpeg");

    private final MyntraOperationsService operations;
    private final MyntraCallbackService callbacks;

    public MyntraController(MyntraOperationsService operations, MyntraCallbackService callbacks) {
        this.operations = operations;
        this.callbacks = callbacks;
    }

    @GetMapping("/contract")
    public List<MyntraContract.Entry> contract() {
        return MyntraContract.ENTRIES;
    }

    // ----- credentials & tokens ------------------------------------------------------------------------

    @PutMapping("/connections/{connectionId}/credentials")
    @PreAuthorize("hasRole('OWNER')")
    public ChannelDtos.ChannelResponse upsertCredentials(
            @PathVariable UUID connectionId, @Valid @RequestBody UpsertCredentialsRequest request) {
        return operations.upsertCredentials(connectionId, request);
    }

    /** Masked view only: secrets and tokens are never returned. */
    @GetMapping("/connections/{connectionId}/credentials")
    @PreAuthorize("hasRole('OWNER')")
    public MyntraCredentials.MaskedView getCredentials(@PathVariable UUID connectionId) {
        return operations.getCredentials(connectionId);
    }

    /** Environment only — no secrets. Readable by OWNER and MEMBER. */
    @GetMapping("/connections/{connectionId}/integration-status")
    public MyntraOperationsService.IntegrationStatusView integrationStatus(@PathVariable UUID connectionId) {
        return operations.integrationStatus(connectionId);
    }

    @PostMapping("/connections/{connectionId}/token/generate")
    @PreAuthorize("hasRole('OWNER')")
    public ChannelDtos.ChannelResponse generateToken(@PathVariable UUID connectionId) {
        return operations.generateToken(connectionId);
    }

    @PostMapping("/connections/{connectionId}/token/refresh")
    @PreAuthorize("hasRole('OWNER')")
    public CallResult refreshToken(@PathVariable UUID connectionId) {
        return operations.refreshToken(connectionId);
    }

    // ----- inventory & catalog -------------------------------------------------------------------------

    @PostMapping("/connections/{connectionId}/inventory/update")
    public CallResult updateInventory(
            @PathVariable UUID connectionId, @Valid @RequestBody InventoryUpdateRequest request) {
        return operations.updateInventory(connectionId, request);
    }

    @PostMapping("/connections/{connectionId}/inventory/failure-ack")
    public CallResult failureAck(
            @PathVariable UUID connectionId, @Valid @RequestBody MyntraDtos.Endpoint endpoint) {
        return operations.failureInventoryAck(connectionId, endpoint, null);
    }

    @PostMapping("/connections/{connectionId}/inventory/search")
    public CallResult searchInventory(
            @PathVariable UUID connectionId, @Valid @RequestBody InventorySearchRequest request) {
        return operations.searchInventory(connectionId, request.skus());
    }

    @PutMapping("/connections/{connectionId}/discount/override")
    public CallResult discountOverride(
            @PathVariable UUID connectionId, @Valid @RequestBody DiscountOverrideRequest request) {
        return operations.discountOverride(connectionId, request);
    }

    @PutMapping("/connections/{connectionId}/expiry/update")
    public CallResult expiryUpdate(
            @PathVariable UUID connectionId, @Valid @RequestBody ExpiryUpdateRequest request) {
        return operations.expiryUpdate(connectionId, request);
    }

    @PutMapping("/connections/{connectionId}/catalog/skus")
    public CallResult upsertSkus(@PathVariable UUID connectionId, @Valid @RequestBody SkuPriceRequest request) {
        return operations.upsertSkus(connectionId, request);
    }

    @PutMapping("/connections/{connectionId}/catalog/warehouses")
    public CallResult upsertWarehouses(
            @PathVariable UUID connectionId, @Valid @RequestBody WarehouseSkusRequest request) {
        return operations.upsertWarehouses(connectionId, request);
    }

    // ----- order lifecycle -----------------------------------------------------------------------------

    @PutMapping("/connections/{connectionId}/orders/{sellerOrderId}/accept")
    public CallResult accept(
            @PathVariable UUID connectionId,
            @PathVariable String sellerOrderId,
            @Valid @RequestBody AcceptOrderRequest request) {
        return operations.acceptOrder(connectionId, sellerOrderId, request);
    }

    @PutMapping("/connections/{connectionId}/orders/{sellerOrderId}/reject")
    public CallResult reject(
            @PathVariable UUID connectionId,
            @PathVariable String sellerOrderId,
            @Valid @RequestBody RejectOrderRequest request) {
        return operations.rejectOrder(connectionId, sellerOrderId, request);
    }

    @PutMapping("/connections/{connectionId}/orders/ready-to-dispatch")
    public CallResult readyToDispatch(
            @PathVariable UUID connectionId, @Valid @RequestBody ReadyToDispatchRequest request) {
        return operations.readyToDispatch(connectionId, request);
    }

    @PutMapping("/connections/{connectionId}/tracking-numbers/{trackingNumber}/ready-to-ship")
    public CallResult readyToShip(@PathVariable UUID connectionId, @PathVariable String trackingNumber) {
        return operations.readyToShip(connectionId, trackingNumber);
    }

    @PutMapping("/connections/{connectionId}/orders/{sellerOrderId}/cancel-items")
    public CallResult cancelItems(
            @PathVariable UUID connectionId,
            @PathVariable String sellerOrderId,
            @Valid @RequestBody CancelItemsRequest request) {
        return operations.cancelItems(connectionId, sellerOrderId, request);
    }

    @GetMapping("/connections/{connectionId}/orders/{sellerOrderId}")
    public CallResult getOrder(@PathVariable UUID connectionId, @PathVariable String sellerOrderId) {
        return operations.getOrder(connectionId, sellerOrderId);
    }

    // ----- links, packets, documents -------------------------------------------------------------------

    @PostMapping("/connections/{connectionId}/orders/{sellerOrderId}/link")
    @ResponseStatus(HttpStatus.CREATED)
    public MyntraDtos.OrderLinkResponse linkOrder(
            @PathVariable UUID connectionId,
            @PathVariable String sellerOrderId,
            @Valid @RequestBody LinkOrderRequest request) {
        return operations.linkOrder(connectionId, sellerOrderId, request.orderId());
    }

    @GetMapping("/connections/{connectionId}/links")
    public List<MyntraDtos.OrderLinkResponse> listLinks(@PathVariable UUID connectionId) {
        return operations.listLinks(connectionId);
    }

    @PostMapping("/connections/{connectionId}/packets")
    @ResponseStatus(HttpStatus.CREATED)
    public MyntraDtos.PacketRefResponse registerPacket(
            @PathVariable UUID connectionId, @Valid @RequestBody RegisterPacketRequest request) {
        return operations.registerPacket(connectionId, request);
    }

    @GetMapping("/connections/{connectionId}/packets")
    public List<MyntraDtos.PacketRefResponse> listPackets(@PathVariable UUID connectionId) {
        return operations.listPackets(connectionId);
    }

    @GetMapping("/connections/{connectionId}/packets/{packetId}")
    public CallResult getPacket(@PathVariable UUID connectionId, @PathVariable String packetId) {
        return operations.getPacket(connectionId, packetId);
    }

    @GetMapping("/connections/{connectionId}/packets/{packetId}/invoice-details")
    public CallResult invoiceDetails(@PathVariable UUID connectionId, @PathVariable String packetId) {
        return operations.getInvoiceDetails(connectionId, packetId);
    }

    @PostMapping("/connections/{connectionId}/packets/{packetId}/documents/invoice")
    @ResponseStatus(HttpStatus.CREATED)
    public MyntraDtos.DocumentFetchResponse fetchInvoice(
            @PathVariable UUID connectionId, @PathVariable String packetId) {
        return operations.fetchDocument(connectionId, packetId, MyntraDocumentType.INVOICE);
    }

    @PostMapping("/connections/{connectionId}/packets/{packetId}/documents/shipping-label")
    @ResponseStatus(HttpStatus.CREATED)
    public MyntraDtos.DocumentFetchResponse fetchShippingLabel(
            @PathVariable UUID connectionId, @PathVariable String packetId) {
        return operations.fetchDocument(connectionId, packetId, MyntraDocumentType.SHIPPING_LABEL);
    }

    @GetMapping("/connections/{connectionId}/packets/{packetId}/documents")
    public List<MyntraDtos.DocumentResponse> listDocuments(
            @PathVariable UUID connectionId, @PathVariable String packetId) {
        return operations.listDocuments(connectionId, packetId);
    }

    @GetMapping("/documents/{documentId}/content")
    public ResponseEntity<byte[]> documentContent(@PathVariable UUID documentId) {
        MyntraOperationsService.DocumentContent content = operations.loadDocument(documentId);
        String type = content.meta().contentType();
        MediaType mediaType = type != null && INLINE_SAFE_TYPES.contains(type)
                ? MediaType.parseMediaType(type)
                : MediaType.APPLICATION_OCTET_STREAM;
        return ResponseEntity.ok()
                .contentType(mediaType)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("myntra-" + content.meta().docType().toLowerCase().replace('_', '-')
                                        + extensionFor(mediaType))
                                .build()
                                .toString())
                .body(content.bytes());
    }

    private static String extensionFor(MediaType type) {
        if (MediaType.APPLICATION_PDF.equals(type)) {
            return ".pdf";
        }
        if (MediaType.IMAGE_PNG.equals(type)) {
            return ".png";
        }
        if (MediaType.IMAGE_JPEG.equals(type)) {
            return ".jpg";
        }
        return ".bin";
    }

    /** Full raw body of a captured callback (the inbound-events list only holds a truncated copy). */
    @GetMapping(value = "/callbacks/{eventId}/raw", produces = MediaType.TEXT_PLAIN_VALUE)
    @PreAuthorize("hasRole('OWNER')")
    public String rawCallback(@PathVariable UUID eventId) {
        return callbacks.rawBody(eventId);
    }

    // ----- Mockify simulator (refused for PRODUCTION connections) --------------------------------------

    @PostMapping("/connections/{connectionId}/simulator/orders")
    public CallResult mockOrder(@PathVariable UUID connectionId, @Valid @RequestBody MockOrderRequest request) {
        return operations.createMockOrder(connectionId, request);
    }

    @PutMapping("/connections/{connectionId}/simulator/packets/{packetId}/shipped")
    public CallResult shipped(
            @PathVariable UUID connectionId,
            @PathVariable String packetId,
            @Valid @RequestBody SimulatorPacketRequest request) {
        return operations.simulatePacketEvent(connectionId, packetId, "shipped", request);
    }

    @PutMapping("/connections/{connectionId}/simulator/packets/{packetId}/delivered")
    public CallResult delivered(
            @PathVariable UUID connectionId,
            @PathVariable String packetId,
            @Valid @RequestBody SimulatorPacketRequest request) {
        return operations.simulatePacketEvent(connectionId, packetId, "delivered", request);
    }

    @PutMapping("/connections/{connectionId}/simulator/packets/{packetId}/lost")
    public CallResult lost(
            @PathVariable UUID connectionId,
            @PathVariable String packetId,
            @Valid @RequestBody SimulatorPacketRequest request) {
        return operations.simulatePacketEvent(connectionId, packetId, "lost", request);
    }

    @PutMapping("/connections/{connectionId}/simulator/orders/{sellerOrderId}/item-cancellation")
    public CallResult itemCancellation(
            @PathVariable UUID connectionId,
            @PathVariable String sellerOrderId,
            @Valid @RequestBody SimulatorOrderLinesRequest request) {
        return operations.simulateItemCancellation(connectionId, sellerOrderId, request);
    }

    @PutMapping("/connections/{connectionId}/simulator/orders/{sellerOrderId}/onhold")
    public CallResult onHold(
            @PathVariable UUID connectionId,
            @PathVariable String sellerOrderId,
            @Valid @RequestBody SimulatorOrderLinesRequest request) {
        return operations.simulateOnHold(connectionId, sellerOrderId, request);
    }

    @PutMapping("/connections/{connectionId}/simulator/orders/{sellerOrderId}/unhold")
    public CallResult unhold(
            @PathVariable UUID connectionId,
            @PathVariable String sellerOrderId,
            @RequestBody(required = false) SimulatorFlatRequest request) {
        return operations.simulateUnhold(connectionId, sellerOrderId, orEmpty(request));
    }

    /** Documented as unavailable by Myntra: answers 501 and never calls the marketplace. */
    @PutMapping("/connections/{connectionId}/simulator/orders/{sellerOrderId}/assignment-update")
    public CallResult assignmentUpdate(@PathVariable UUID connectionId, @PathVariable String sellerOrderId) {
        return operations.assignmentUpdate(connectionId);
    }

    @PostMapping("/connections/{connectionId}/simulator/returns/rto/{packetId}")
    public CallResult rto(
            @PathVariable UUID connectionId,
            @PathVariable String packetId,
            @RequestBody(required = false) SimulatorFlatRequest request) {
        return operations.simulateRtoCreate(connectionId, packetId, orEmpty(request));
    }

    @PutMapping("/connections/{connectionId}/simulator/returns/rto/{packetId}/update")
    public CallResult rtoUpdate(
            @PathVariable UUID connectionId,
            @PathVariable String packetId,
            @RequestBody(required = false) SimulatorFlatRequest request) {
        return operations.simulateRtoUpdate(connectionId, packetId, orEmpty(request));
    }

    @PostMapping("/connections/{connectionId}/simulator/returns/rtv")
    public CallResult rtv(@PathVariable UUID connectionId, @Valid @RequestBody ReturnSimulatorRequest request) {
        return operations.simulateRtvCreate(connectionId, request);
    }

    @PutMapping("/connections/{connectionId}/simulator/returns/rtv/{returnId}/update")
    public CallResult rtvUpdate(
            @PathVariable UUID connectionId,
            @PathVariable String returnId,
            @RequestBody(required = false) SimulatorFlatRequest request) {
        return operations.simulateRtvUpdate(connectionId, returnId, orEmpty(request));
    }

    private static SimulatorFlatRequest orEmpty(SimulatorFlatRequest request) {
        return request == null ? new SimulatorFlatRequest(null, null, null, null) : request;
    }
}
