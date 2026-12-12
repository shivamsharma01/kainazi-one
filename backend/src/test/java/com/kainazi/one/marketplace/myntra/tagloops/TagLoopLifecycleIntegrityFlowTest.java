package com.kainazi.one.marketplace.myntra.tagloops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class TagLoopLifecycleIntegrityFlowTest {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TagLoopWorkflowService workflow;

    @Autowired
    private TagLoopAssignmentRepository assignments;

    @Test
    void completedJobsLocksReimportOverridesAndWorkbookVersions() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Tag Life " + suffix, "tag-life-" + suffix + "@tag.test");
        String connectionId = createActiveChannel(seller, "MYNTRA", "Life " + suffix, "LIFE-" + suffix);
        byte[] template = workbook(List.of("Pack Log ID", "SKU Code", "Tag Loop"), List.of());

        // --- Happy path to GENERATED ---
        String jobId = createJob(seller, connectionId);
        byte[] source = workbook(
                List.of("Pack Log ID", "SKU Code"),
                List.of(List.of("PL-1", "SKU-A"), List.of("PL-2", "SKU-B")));
        uploadSource(seller, connectionId, jobId, source);
        uploadTemplate(seller, connectionId, jobId, template);

        // Start value assign, then change start; derived rows update, explicit override sticks.
        MvcResult firstAssign = mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTagLoop\":\"MP00010\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP00010')]").isNotEmpty())
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP00011')]").isNotEmpty())
                .andReturn();
        @SuppressWarnings("unchecked")
        List<String> overrideIds = JsonPath.read(
                firstAssign.getResponse().getContentAsString(), "$.rows[?(@.assignedTagLoop=='MP00011')].id");
        String overrideRowId = overrideIds.getFirst();

        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startTagLoop":"MP00020","rowOverrides":[{"rowId":"%s","tagLoop":"MP99999"}]}
                                """.formatted(overrideRowId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.startTagLoop").value("MP00020"))
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP00020')]").isNotEmpty())
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP99999')]").isNotEmpty())
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP00021')]").isEmpty());

        // Preserve sellerEdited override when only start changes (no override payload).
        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTagLoop\":\"MP00030\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP00030')]").isNotEmpty())
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP99999')]").isNotEmpty());

        mockMvc.perform(post(base(connectionId, jobId) + "/generate")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("GENERATED"));
        MvcResult download1 = mockMvc.perform(get(base(connectionId, jobId) + "/download")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andReturn();
        String checksum1 = JsonPath.read(
                mockMvc.perform(get(base(connectionId, jobId)).header("Authorization", bearer(seller)))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.generatedChecksum");
        assertThat(download1.getResponse().getContentAsByteArray().length).isGreaterThan(100);

        // Reassign clears current workbook download until regenerate.
        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startTagLoop":"MP00040","rowOverrides":[{"rowId":"%s","tagLoop":"MP99999"}]}
                                """.formatted(overrideRowId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.generatedChecksum").value(org.hamcrest.Matchers.nullValue()));
        mockMvc.perform(get(base(connectionId, jobId) + "/download").header("Authorization", bearer(seller)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post(base(connectionId, jobId) + "/generate")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("GENERATED"));
        String checksum2 = JsonPath.read(
                mockMvc.perform(get(base(connectionId, jobId)).header("Authorization", bearer(seller)))
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.generatedChecksum");
        assertThat(checksum2).isNotEqualTo(checksum1);

        // Failed reupload blocks completion; successful reupload enables it.
        byte[] badReupload = workbook(
                List.of("Pack Log ID", "SKU Code", "Tag Loop"),
                List.of(List.of("WRONG", "SKU-A", "X")));
        mockMvc.perform(multipart(base(connectionId, jobId) + "/reupload")
                        .file(new MockMultipartFile("file", "bad.xlsx", XLSX, badReupload))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("GENERATED"))
                .andExpect(jsonPath("$.reuploadMatch").value(false));
        mockMvc.perform(post(base(connectionId, jobId) + "/complete")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmPortalUploadReminder\":true}"))
                .andExpect(status().isConflict());

        MvcResult genDownload = mockMvc.perform(get(base(connectionId, jobId) + "/download")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andReturn();
        byte[] goodReupload = genDownload.getResponse().getContentAsByteArray();
        mockMvc.perform(multipart(base(connectionId, jobId) + "/reupload")
                        .file(new MockMultipartFile("file", "good.xlsx", XLSX, goodReupload))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REUPLOAD_VALIDATED"))
                .andExpect(jsonPath("$.reuploadMatch").value(true));

        // Concurrent complete: exactly one success.
        UUID jobUuid = UUID.fromString(jobId);
        UUID connUuid = UUID.fromString(connectionId);
        List<Integer> completes = runBarrier(2, () -> withTenant(seller, () -> workflow.complete(
                connUuid, jobUuid, new TagLoopDtos.ConfirmRequest(true))));
        assertEquals(1, completes.stream().filter(s -> s == 200).count());
        assertTrue(completes.stream().anyMatch(s -> s == 409));
        mockMvc.perform(get(base(connectionId, jobId)).header("Authorization", bearer(seller)))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        long reserved = assignments
                .findByTenantIdAndChannelConnectionIdAndTagLoopValueIn(
                        UUID.fromString(seller.tenantId()),
                        connUuid,
                        List.of("MP00040", "MP99999"))
                .size();
        assertThat(reserved).isEqualTo(2);

        // Completed job cannot be reopened / completed again / reuploaded.
        mockMvc.perform(post(base(connectionId, jobId) + "/complete")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmPortalUploadReminder\":true}"))
                .andExpect(status().isConflict());
        mockMvc.perform(multipart(base(connectionId, jobId) + "/reupload")
                        .file(new MockMultipartFile("file", "again.xlsx", XLSX, goodReupload))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isConflict());
        mockMvc.perform(multipart(base(connectionId, jobId) + "/source")
                        .file(new MockMultipartFile("file", "src.xlsx", XLSX, source))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isConflict());

        // Corrected-source reimport on a mutable job (unique row numbers).
        String reimportJob = createJob(seller, connectionId);
        uploadSource(seller, connectionId, reimportJob, source);
        uploadTemplate(seller, connectionId, reimportJob, template);
        byte[] corrected = workbook(
                List.of("Pack Log ID", "SKU Code"),
                List.of(List.of("PL-1", "SKU-A"), List.of("PL-3", "SKU-C")));
        mockMvc.perform(multipart(base(connectionId, reimportJob) + "/source")
                        .file(new MockMultipartFile("file", "corrected.xlsx", XLSX, corrected))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECONCILED"))
                .andExpect(jsonPath("$.sourceRowCount").value(2))
                .andExpect(jsonPath("$.rows[?(@.packLogId=='PL-3')]").isNotEmpty())
                .andExpect(jsonPath("$.rows[?(@.packLogId=='PL-2')]").isEmpty());

        // Concurrent jobs claiming the same value: only one assign succeeds.
        String raceA = createJob(seller, connectionId);
        String raceB = createJob(seller, connectionId);
        byte[] oneRow = workbook(List.of("Pack Log ID", "SKU Code"), List.of(List.of("PL-R1", "SKU-R")));
        uploadSource(seller, connectionId, raceA, oneRow);
        uploadSource(seller, connectionId, raceB, oneRow);
        uploadTemplate(seller, connectionId, raceA, template);
        uploadTemplate(seller, connectionId, raceB, template);
        mockMvc.perform(post(base(connectionId, raceA) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTagLoop\":\"MP70000\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post(base(connectionId, raceA) + "/generate")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk());
        mockMvc.perform(post(base(connectionId, raceA) + "/complete")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmPortalUploadReminder\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(post(base(connectionId, raceB) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTagLoop\":\"MP70000\"}"))
                .andExpect(status().isConflict());
    }

    private List<Integer> runBarrier(int threads, Runnable action) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await(30, TimeUnit.SECONDS);
                try {
                    action.run();
                    return 200;
                } catch (ApiException ex) {
                    return ex.getStatus();
                } catch (OptimisticLockingFailureException | PessimisticLockingFailureException ex) {
                    return 409;
                } catch (RuntimeException ex) {
                    Throwable cause = ex;
                    while (cause != null) {
                        if (cause instanceof ApiException api) {
                            return api.getStatus();
                        }
                        if (cause instanceof OptimisticLockingFailureException
                                || cause instanceof PessimisticLockingFailureException) {
                            return 409;
                        }
                        cause = cause.getCause();
                    }
                    throw ex;
                }
            }));
        }
        assertTrue(ready.await(30, TimeUnit.SECONDS));
        go.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(60, TimeUnit.SECONDS));
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get());
        }
        return statuses;
    }

    private void withTenant(Session seller, Runnable action) {
        TenantContext.set(new TenantContext.TenantPrincipal(
                seller.userId(), seller.tenantIdUuid(), "OWNER", seller.email()));
        try {
            action.run();
        } finally {
            TenantContext.clear();
        }
    }

    private String createJob(Session seller, String connectionId) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(created.getResponse().getContentAsString(), "$.id");
    }

    private void uploadSource(Session seller, String connectionId, String jobId, byte[] source) throws Exception {
        mockMvc.perform(multipart(base(connectionId, jobId) + "/source")
                        .file(new MockMultipartFile("file", "pack-log.xlsx", XLSX, source))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk());
    }

    private void uploadTemplate(Session seller, String connectionId, String jobId, byte[] template) throws Exception {
        mockMvc.perform(multipart(base(connectionId, jobId) + "/template")
                        .file(new MockMultipartFile("file", "tag-template.xlsx", XLSX, template))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk());
    }

    private String base(String connectionId, String jobId) {
        return "/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs/" + jobId;
    }

    private static byte[] workbook(List<String> headers, List<List<String>> data) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                header.createCell(i).setCellValue(headers.get(i));
            }
            for (int r = 0; r < data.size(); r++) {
                Row row = sheet.createRow(r + 1);
                List<String> values = data.get(r);
                for (int c = 0; c < values.size(); c++) {
                    row.createCell(c).setCellValue(values.get(c));
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    private String createActiveChannel(Session session, String type, String name, String externalId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/channels")
                        .header("Authorization", bearer(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"channelType":"%s","displayName":"%s","externalAccountId":"%s"}
                                """.formatted(type, name, externalId)))
                .andExpect(status().isCreated())
                .andReturn();
        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(patch("/api/channels/" + id + "/status")
                        .header("Authorization", bearer(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        return id;
    }

    private Session register(String companyName, String email) throws Exception {
        MvcResult registered = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"companyName":"%s","displayName":"Owner","email":"%s","password":"password1"}
                                """.formatted(companyName, email)))
                .andExpect(status().isCreated())
                .andReturn();
        String body = registered.getResponse().getContentAsString();
        return new Session(
                JsonPath.read(body, "$.accessToken"),
                JsonPath.read(body, "$.user.tenantId"),
                UUID.fromString(JsonPath.read(body, "$.user.userId")),
                email);
    }

    private String bearer(Session session) {
        return "Bearer " + session.token();
    }

    private record Session(String token, String tenantId, UUID userId, String email) {
        UUID tenantIdUuid() {
            return UUID.fromString(tenantId);
        }
    }
}
