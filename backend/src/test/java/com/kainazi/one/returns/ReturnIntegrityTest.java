package com.kainazi.one.returns;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kainazi.one.tenancy.TenantContext;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ReturnIntegrityTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ReturnService returnService;

    @Test
    void quantityAccountingReinspectionRtoAndArchivedSku() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Ret Int " + suffix, "owner-rint-" + suffix + "@ret.test");
        String channel = createChannel(seller.token(), "Chan " + suffix);
        String product = createProduct(seller.token(), "Prod");
        String sku = createSku(seller.token(), product, "SKU-" + suffix);
        String warehouse = createWarehouse(seller.token(), "WH", "WH-" + suffix);
        receive(seller.token(), sku, warehouse, 20);

        DispatchedOrder dispatched = dispatchOrder(seller.token(), channel, sku, warehouse, 6);

        MvcResult created = mockMvc.perform(post("/api/orders/" + dispatched.orderId() + "/returns")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reason":"Customer return",
                                  "items":[{"orderItemId":"%s","quantity":2}]
                                }
                                """.formatted(dispatched.orderItemId())))
                .andExpect(status().isCreated())
                .andReturn();
        String returnId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        String returnItemId = JsonPath.read(created.getResponse().getContentAsString(), "$.items[0].id");

        mockMvc.perform(post("/api/returns/" + returnId + "/approve")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + returnId + "/mark-in-transit")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        String receiveBody = """
                {
                  "receivingWarehouseId":"%s",
                  "items":[{"returnItemId":"%s","receivedQuantity":2}]
                }
                """.formatted(warehouse, returnItemId);
        mockMvc.perform(post("/api/returns/" + returnId + "/receive")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiveBody))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + returnId + "/receive")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiveBody))
                .andExpect(status().isConflict());

        // Exceed received
        mockMvc.perform(post("/api/returns/" + returnId + "/inspect")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[{
                                    "returnItemId":"%s",
                                    "acceptedQuantity":2,
                                    "rejectedQuantity":1,
                                    "disposition":"RESTOCK",
                                    "restockQuantity":0
                                  }]
                                }
                                """.formatted(returnItemId)))
                .andExpect(status().isConflict());

        // Incomplete accounting cannot complete
        mockMvc.perform(post("/api/returns/" + returnId + "/inspect")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[{
                                    "returnItemId":"%s",
                                    "acceptedQuantity":1,
                                    "rejectedQuantity":0,
                                    "disposition":"RESTOCK",
                                    "restockQuantity":0
                                  }]
                                }
                                """.formatted(returnItemId)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + returnId + "/complete")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        // Full accounting + restock, then immutability
        mockMvc.perform(post("/api/returns/" + returnId + "/inspect")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[{
                                    "returnItemId":"%s",
                                    "acceptedQuantity":2,
                                    "rejectedQuantity":0,
                                    "disposition":"RESTOCK",
                                    "restockQuantity":2
                                  }]
                                }
                                """.formatted(returnItemId)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + returnId + "/inspect")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[{
                                    "returnItemId":"%s",
                                    "acceptedQuantity":0,
                                    "rejectedQuantity":2,
                                    "disposition":"DAMAGED",
                                    "restockQuantity":0
                                  }]
                                }
                                """.formatted(returnItemId)))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/returns/" + returnId + "/complete")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + returnId + "/complete")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict());

        // Full accounting on a fresh return for damaged (no sellable increase)
        MvcResult damaged = mockMvc.perform(post("/api/orders/" + dispatched.orderId() + "/returns")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reason":"Damaged parcel",
                                  "items":[{"orderItemId":"%s","quantity":1}]
                                }
                                """.formatted(dispatched.orderItemId())))
                .andExpect(status().isCreated())
                .andReturn();
        String dReturnId = JsonPath.read(damaged.getResponse().getContentAsString(), "$.id");
        String dItemId = JsonPath.read(damaged.getResponse().getContentAsString(), "$.items[0].id");
        mockMvc.perform(post("/api/returns/" + dReturnId + "/approve")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + dReturnId + "/mark-in-transit")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + dReturnId + "/receive")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"receivingWarehouseId":"%s","items":[{"returnItemId":"%s","receivedQuantity":1}]}
                                """.formatted(warehouse, dItemId)))
                .andExpect(status().isOk());
        int onHandBefore = JsonPath.read(
                mockMvc.perform(get("/api/inventory/balances?skuId=" + sku)
                                .header("Authorization", "Bearer " + seller.token()))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.items[0].onHandQuantity");
        mockMvc.perform(post("/api/returns/" + dReturnId + "/inspect")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[{
                                    "returnItemId":"%s",
                                    "acceptedQuantity":0,
                                    "rejectedQuantity":1,
                                    "disposition":"QUARANTINE",
                                    "restockQuantity":0
                                  }]
                                }
                                """.formatted(dItemId)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + dReturnId + "/complete")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(onHandBefore));

        // RTO eligibility
        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/rto")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"RTO","items":[{"orderItemId":"%s","quantity":1}]}
                                """.formatted(dispatched.orderItemId())))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/shipments/" + dispatched.shipmentId() + "/rto")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Dup RTO","items":[{"orderItemId":"%s","quantity":1}]}
                                """.formatted(dispatched.orderItemId())))
                .andExpect(status().isConflict());

        // Delivered shipment cannot RTO
        DispatchedOrder delivered = dispatchOrder(seller.token(), channel, sku, warehouse, 1);
        mockMvc.perform(post("/api/courier-configurations")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"providerCode":"MANUAL","displayName":"Manual","environment":"TEST"}
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/shipments/" + delivered.shipmentId() + "/book-manual")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"trackingNumber\":\"AWB-DEL\",\"carrierName\":\"C\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/shipments/" + delivered.shipmentId() + "/tracking")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\",\"description\":\"Done\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/shipments/" + delivered.shipmentId() + "/rto")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"late RTO\"}"))
                .andExpect(status().isConflict());

        // Archived SKU: not reservable; return restock still allowed
        mockMvc.perform(patch("/api/skus/" + sku + "/archive")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/inventory/reservations")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":1,"referenceId":"manual-%s"}
                                """.formatted(sku, warehouse, suffix)))
                .andExpect(status().isBadRequest());

        // Complete first return after fixing: create new return for restock of archived SKU from remaining qty
        // Use remaining eligibility on original order (1 unit left after 2+1 requested)
        MvcResult archReturn = mockMvc.perform(post("/api/orders/" + dispatched.orderId() + "/returns")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reason":"Archived restock",
                                  "items":[{"orderItemId":"%s","quantity":1}]
                                }
                                """.formatted(dispatched.orderItemId())))
                .andExpect(status().isCreated())
                .andReturn();
        String aId = JsonPath.read(archReturn.getResponse().getContentAsString(), "$.id");
        String aItem = JsonPath.read(archReturn.getResponse().getContentAsString(), "$.items[0].id");
        mockMvc.perform(post("/api/returns/" + aId + "/approve")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + aId + "/mark-in-transit")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + aId + "/receive")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"receivingWarehouseId":"%s","items":[{"returnItemId":"%s","receivedQuantity":1}]}
                                """.formatted(warehouse, aItem)))
                .andExpect(status().isOk());
        int beforeRestock = JsonPath.read(
                mockMvc.perform(get("/api/inventory/balances?skuId=" + sku)
                                .header("Authorization", "Bearer " + seller.token()))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.items[0].onHandQuantity");
        mockMvc.perform(post("/api/returns/" + aId + "/inspect")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[{
                                    "returnItemId":"%s",
                                    "acceptedQuantity":1,
                                    "rejectedQuantity":0,
                                    "disposition":"RESTOCK",
                                    "restockQuantity":1
                                  }]
                                }
                                """.formatted(aItem)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(beforeRestock + 1));
        mockMvc.perform(get("/api/skus/" + sku).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("ARCHIVED"));

        mockMvc.perform(post("/api/inventory/write-off")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "skuId":"%s",
                                  "warehouseId":"%s",
                                  "quantity":1,
                                  "referenceId":"wo-%s",
                                  "reason":"Write off archived damaged unit"
                                }
                                """.formatted(sku, warehouse, suffix)))
                .andExpect(status().isCreated());
        // Idempotent write-off
        mockMvc.perform(post("/api/inventory/write-off")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "skuId":"%s",
                                  "warehouseId":"%s",
                                  "quantity":1,
                                  "referenceId":"wo-%s",
                                  "reason":"Write off archived damaged unit"
                                }
                                """.formatted(sku, warehouse, suffix)))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/inventory/movements?skuId=" + sku + "&movementType=WRITE_OFF")
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items", hasSize(1)));
    }

    @Test
    void concurrentCompletionIsSafe() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Ret Conc " + suffix, "owner-rconc-" + suffix + "@ret.test");
        String channel = createChannel(seller.token(), "Conc " + suffix);
        String product = createProduct(seller.token(), "P");
        String sku = createSku(seller.token(), product, "C-" + suffix);
        String warehouse = createWarehouse(seller.token(), "W", "WC-" + suffix);
        receive(seller.token(), sku, warehouse, 10);
        DispatchedOrder dispatched = dispatchOrder(seller.token(), channel, sku, warehouse, 2);

        MvcResult created = mockMvc.perform(post("/api/orders/" + dispatched.orderId() + "/returns")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"conc","items":[{"orderItemId":"%s","quantity":2}]}
                                """.formatted(dispatched.orderItemId())))
                .andExpect(status().isCreated())
                .andReturn();
        String returnId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        String returnItemId = JsonPath.read(created.getResponse().getContentAsString(), "$.items[0].id");
        mockMvc.perform(post("/api/returns/" + returnId + "/approve")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + returnId + "/mark-in-transit")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + returnId + "/receive")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"receivingWarehouseId":"%s","items":[{"returnItemId":"%s","receivedQuantity":2}]}
                                """.formatted(warehouse, returnItemId)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + returnId + "/inspect")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[{
                                    "returnItemId":"%s",
                                    "acceptedQuantity":2,
                                    "rejectedQuantity":0,
                                    "disposition":"RESTOCK",
                                    "restockQuantity":2
                                  }]
                                }
                                """.formatted(returnItemId)))
                .andExpect(status().isOk());

        AtomicInteger success = new AtomicInteger();
        AtomicInteger conflict = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> f1 = pool.submit(() -> completeWorker(seller, returnId, ready, success, conflict));
            Future<?> f2 = pool.submit(() -> completeWorker(seller, returnId, ready, success, conflict));
            f1.get();
            f2.get();
        } finally {
            pool.shutdownNow();
        }
        assertThat(success.get()).isEqualTo(1);
        assertThat(conflict.get()).isEqualTo(1);
        mockMvc.perform(get("/api/returns/" + returnId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void concurrentInspectionSerializesWithoutDoubleRestockPrep() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Ret Insp " + suffix, "owner-rinsp-" + suffix + "@ret.test");
        String channel = createChannel(seller.token(), "Insp " + suffix);
        String product = createProduct(seller.token(), "P");
        String sku = createSku(seller.token(), product, "I-" + suffix);
        String warehouse = createWarehouse(seller.token(), "W", "WI-" + suffix);
        receive(seller.token(), sku, warehouse, 10);
        DispatchedOrder dispatched = dispatchOrder(seller.token(), channel, sku, warehouse, 2);

        MvcResult created = mockMvc.perform(post("/api/orders/" + dispatched.orderId() + "/returns")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"insp","items":[{"orderItemId":"%s","quantity":2}]}
                                """.formatted(dispatched.orderItemId())))
                .andExpect(status().isCreated())
                .andReturn();
        String returnId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        String returnItemId = JsonPath.read(created.getResponse().getContentAsString(), "$.items[0].id");
        mockMvc.perform(post("/api/returns/" + returnId + "/approve")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + returnId + "/mark-in-transit")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/returns/" + returnId + "/receive")
                        .header("Authorization", "Bearer " + seller.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"receivingWarehouseId":"%s","items":[{"returnItemId":"%s","receivedQuantity":2}]}
                                """.formatted(warehouse, returnItemId)))
                .andExpect(status().isOk());

        AtomicInteger success = new AtomicInteger();
        AtomicInteger conflict = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(2);
        ReturnDtos.InspectRequest inspectRequest = new ReturnDtos.InspectRequest(List.of(new ReturnDtos.InspectItemRequest(
                UUID.fromString(returnItemId),
                2,
                0,
                ReturnDisposition.RESTOCK,
                2,
                null,
                UUID.fromString(warehouse))));
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> f1 = pool.submit(() -> inspectWorker(seller, returnId, inspectRequest, ready, success, conflict));
            Future<?> f2 = pool.submit(() -> inspectWorker(seller, returnId, inspectRequest, ready, success, conflict));
            f1.get();
            f2.get();
        } finally {
            pool.shutdownNow();
        }
        assertThat(success.get()).isEqualTo(1);
        assertThat(conflict.get()).isEqualTo(1);
        mockMvc.perform(get("/api/returns/" + returnId).header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.status").value("INSPECTING"))
                .andExpect(jsonPath("$.items[0].acceptedQuantity").value(2))
                .andExpect(jsonPath("$.items[0].restockedQuantity").value(2))
                .andExpect(jsonPath("$.inventoryMovements", hasSize(1)));
        // Inspect with RESTOCK restocks immediately; concurrent loser must not double-restock.
        mockMvc.perform(get("/api/inventory/balances?skuId=" + sku + "&warehouseId=" + warehouse)
                        .header("Authorization", "Bearer " + seller.token()))
                .andExpect(jsonPath("$.items[0].onHandQuantity").value(10));
    }

    private void inspectWorker(
            Session seller,
            String returnId,
            ReturnDtos.InspectRequest request,
            CountDownLatch ready,
            AtomicInteger success,
            AtomicInteger conflict) {
        TenantContext.set(new TenantContext.TenantPrincipal(
                UUID.fromString(seller.userId()),
                UUID.fromString(seller.tenantId()),
                "OWNER",
                seller.email()));
        try {
            ready.countDown();
            ready.await();
            try {
                returnService.inspect(UUID.fromString(returnId), request);
                success.incrementAndGet();
            } catch (Exception ex) {
                conflict.incrementAndGet();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            TenantContext.clear();
        }
    }

    private void completeWorker(
            Session seller, String returnId, CountDownLatch ready, AtomicInteger success, AtomicInteger conflict) {
        TenantContext.set(new TenantContext.TenantPrincipal(
                UUID.fromString(seller.userId()),
                UUID.fromString(seller.tenantId()),
                "OWNER",
                seller.email()));
        try {
            ready.countDown();
            ready.await();
            try {
                returnService.complete(UUID.fromString(returnId), new ReturnDtos.TransitionRequest(null));
                success.incrementAndGet();
            } catch (Exception ex) {
                conflict.incrementAndGet();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            TenantContext.clear();
        }
    }

    private DispatchedOrder dispatchOrder(String token, String channel, String sku, String warehouse, int qty)
            throws Exception {
        MvcResult order = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "channelConnectionId":"%s",
                                  "customerName":"Buyer",
                                  "shippingAddress":{
                                    "line1":"1 Road","city":"Delhi","state":"Delhi","postalCode":"110001","country":"India"
                                  },
                                  "currency":"INR",
                                  "items":[{"skuId":"%s","warehouseId":"%s","quantity":%d,"unitPrice":10,"discount":0,"tax":0}]
                                }
                                """.formatted(channel, sku, warehouse, qty)))
                .andExpect(status().isCreated())
                .andReturn();
        String orderId = JsonPath.read(order.getResponse().getContentAsString(), "$.id");
        String orderItemId = JsonPath.read(order.getResponse().getContentAsString(), "$.items[0].id");
        mockMvc.perform(post("/api/orders/" + orderId + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        MvcResult ff = mockMvc.perform(post("/api/orders/" + orderId + "/fulfillments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andReturn();
        String fulfillmentId = JsonPath.read(ff.getResponse().getContentAsString(), "$.id");
        String pickTaskId = JsonPath.read(ff.getResponse().getContentAsString(), "$.pickTasks[0].id");
        String fulfillmentItemId = JsonPath.read(ff.getResponse().getContentAsString(), "$.items[0].id");
        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/pick")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":%d}".formatted(qty)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/pick-tasks/" + pickTaskId + "/complete")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        MvcResult pkg = mockMvc.perform(post("/api/fulfillments/" + fulfillmentId + "/packages")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageReference\":\"BOX\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String packageId = JsonPath.read(pkg.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/packages/" + packageId + "/items")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fulfillmentItemId":"%s","quantity":%d}
                                """.formatted(fulfillmentItemId, qty)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/packages/" + packageId + "/pack")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        MvcResult shipment = mockMvc.perform(post("/api/packages/" + packageId + "/dispatch")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andReturn();
        return new DispatchedOrder(
                orderId,
                orderItemId,
                JsonPath.read(shipment.getResponse().getContentAsString(), "$.id"));
    }

    private void receive(String token, String skuId, String warehouseId, int qty) throws Exception {
        mockMvc.perform(post("/api/inventory/receive")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"skuId":"%s","warehouseId":"%s","quantity":%d}
                                """.formatted(skuId, warehouseId, qty)))
                .andExpect(status().isCreated());
    }

    private String createChannel(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/channels")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channelType\":\"MYNTRA\",\"displayName\":\"%s\"}".formatted(name)))
                .andExpect(status().isCreated())
                .andReturn();
        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(patch("/api/channels/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        return id;
    }

    private String createProduct(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\"}".formatted(name)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String createSku(String token, String productId, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/products/" + productId + "/skus")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sellerSkuCode\":\"%s\"}".formatted(code)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private String createWarehouse(String token, String name, String code) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/warehouses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name":"%s","code":"%s","addressLine1":"12 Industrial Road",
                                  "city":"New Delhi","state":"Delhi","postalCode":"110001","country":"India"
                                }
                                """.formatted(name, code)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private Session register(String companyName, String email) throws Exception {
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "companyName": "%s",
                                  "displayName": "Owner",
                                  "email": "%s",
                                  "password": "password1"
                                }
                                """.formatted(companyName, email)))
                .andExpect(status().isCreated())
                .andReturn();
        String body = registered.getResponse().getContentAsString();
        return new Session(
                JsonPath.read(body, "$.accessToken"),
                JsonPath.read(body, "$.user.userId").toString(),
                JsonPath.read(body, "$.user.tenantId").toString(),
                email);
    }

    private record Session(String token, String userId, String tenantId, String email) {}

    private record DispatchedOrder(String orderId, String orderItemId, String shipmentId) {}
}
