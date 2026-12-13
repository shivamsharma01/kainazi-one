package com.kainazi.one.marketplace.myntra.tagloops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/**
 * F-15: rowOverrides must fail closed with 400 (never 401), without partially mutating the job or
 * clearing a previously generated workbook.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class TagLoopAssignValidationFlowTest {

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void rowOverridesValidateWithoutPartialMutationOrAuthMisclassification() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Tag Val " + suffix, "owner-tlv-" + suffix + "@tag.test");
        String connectionId = createActiveChannel(seller, "MYNTRA", "Myntra Val " + suffix, "TAGV-" + suffix);

        String jobId = createJob(seller, connectionId);
        byte[] source = workbook(
                List.of("Pack Log ID", "SKU Code"),
                List.of(List.of("PL-1", "SKU-A"), List.of("PL-2", "SKU-B"), List.of("PL-1", "SKU-DUP")));
        byte[] template = workbook(List.of("Pack Log ID", "SKU Code", "Tag Loop"), List.of());
        uploadSource(seller, connectionId, jobId, source);
        uploadTemplate(seller, connectionId, jobId, template);

        MvcResult baseline = mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTagLoop\":\"MP00010\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP00010')]").isNotEmpty())
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP00011')]").isNotEmpty())
                .andReturn();

        @SuppressWarnings("unchecked")
        List<String> eligibleIds = JsonPath.read(
                baseline.getResponse().getContentAsString(), "$.rows[?(@.rowStatus=='ASSIGNED')].id");
        assertThat(eligibleIds).hasSize(2);
        String rowA = eligibleIds.get(0);
        String rowB = eligibleIds.get(1);

        @SuppressWarnings("unchecked")
        List<String> rejectedIds = JsonPath.read(
                baseline.getResponse().getContentAsString(), "$.rows[?(@.rowStatus=='REJECTED')].id");
        assertThat(rejectedIds).isNotEmpty();
        String rejectedRowId = rejectedIds.getFirst();

        // Valid override accepted and applied.
        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startTagLoop":"MP00020","rowOverrides":[{"rowId":"%s","tagLoop":"MP99999"}]}
                                """.formatted(rowB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP00020')]").isNotEmpty())
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP99999')]").isNotEmpty());

        // Seller-edited override sticks when only start changes.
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
        String checksumBefore = JsonPath.read(
                mockMvc.perform(get(base(connectionId, jobId)).header("Authorization", bearer(seller)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString(),
                "$.generatedChecksum");
        assertThat(checksumBefore).isNotBlank();
        mockMvc.perform(get(base(connectionId, jobId) + "/download").header("Authorization", bearer(seller)))
                .andExpect(status().isOk());

        // Blank tagLoop → 400 (bean validation), not 401; workbook intact.
        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startTagLoop":"MP00040","rowOverrides":[{"rowId":"%s","tagLoop":"   "}]}
                                """.formatted(rowA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertGeneratedIntact(seller, connectionId, jobId, checksumBefore);

        // Missing tagLoop → 400, not NPE/401.
        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startTagLoop":"MP00040","rowOverrides":[{"rowId":"%s"}]}
                                """.formatted(rowA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        assertGeneratedIntact(seller, connectionId, jobId, checksumBefore);

        // Null list entry → 400.
        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startTagLoop":"MP00040","rowOverrides":[null]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        assertGeneratedIntact(seller, connectionId, jobId, checksumBefore);

        // Blank / missing rowId → 400.
        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startTagLoop":"MP00040","rowOverrides":[{"rowId":null,"tagLoop":"MP88888"}]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        assertGeneratedIntact(seller, connectionId, jobId, checksumBefore);

        // Malformed rowId → 400 (unreadable body / type mismatch), not 401.
        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startTagLoop":"MP00040","rowOverrides":[{"rowId":"not-a-uuid","tagLoop":"MP88888"}]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        assertGeneratedIntact(seller, connectionId, jobId, checksumBefore);

        // Unknown row id → 400; no mutation.
        String unknownRow = UUID.randomUUID().toString();
        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startTagLoop":"MP00040","rowOverrides":[{"rowId":"%s","tagLoop":"MP88888"}]}
                                """.formatted(unknownRow)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("Unknown")));
        assertGeneratedIntact(seller, connectionId, jobId, checksumBefore);

        // Ineligible (REJECTED) row id → 400.
        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startTagLoop":"MP00040","rowOverrides":[{"rowId":"%s","tagLoop":"MP88888"}]}
                                """.formatted(rejectedRowId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("not eligible")));
        assertGeneratedIntact(seller, connectionId, jobId, checksumBefore);

        // Duplicate row ids in payload → 400.
        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startTagLoop":"MP00040","rowOverrides":[
                                  {"rowId":"%s","tagLoop":"MP88881"},
                                  {"rowId":"%s","tagLoop":"MP88882"}
                                ]}
                                """.formatted(rowA, rowA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("Duplicate")));
        assertGeneratedIntact(seller, connectionId, jobId, checksumBefore);

        // Oversized tagLoop (>120) → 400 VALIDATION_FAILED, not DB 409.
        String oversized = "X".repeat(121);
        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"startTagLoop":"MP00040","rowOverrides":[{"rowId":"%s","tagLoop":"%s"}]}
                                """.formatted(rowA, oversized)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertGeneratedIntact(seller, connectionId, jobId, checksumBefore);

        // Unauthenticated → 401 (not reclassified from validation).
        mockMvc.perform(post(base(connectionId, jobId) + "/assign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTagLoop\":\"MP00040\"}"))
                .andExpect(status().isUnauthorized());

        // Cross-tenant job access → 404 (not 401).
        Session other = register("Tag Val B " + suffix, "owner-tlv-b-" + suffix + "@tag.test");
        String otherConnection = createActiveChannel(other, "MYNTRA", "Other Val " + suffix, "TAGVO-" + suffix);
        mockMvc.perform(post(base(otherConnection, jobId) + "/assign")
                        .header("Authorization", bearer(other))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTagLoop\":\"MP00040\"}"))
                .andExpect(status().isNotFound());

        // Assignments unchanged after failed overrides (seller edit still MP99999).
        mockMvc.perform(get(base(connectionId, jobId)).header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("GENERATED"))
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP99999')]").isNotEmpty())
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP00030')]").isNotEmpty());
    }

    private void assertGeneratedIntact(Session seller, String connectionId, String jobId, String checksum)
            throws Exception {
        MvcResult job = mockMvc.perform(get(base(connectionId, jobId)).header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("GENERATED"))
                .andExpect(jsonPath("$.generatedChecksum").value(checksum))
                .andReturn();
        assertThat((String) JsonPath.read(job.getResponse().getContentAsString(), "$.generatedChecksum"))
                .isEqualTo(checksum);
        mockMvc.perform(get(base(connectionId, jobId) + "/download").header("Authorization", bearer(seller)))
                .andExpect(status().isOk());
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
        return new Session(JsonPath.read(registered.getResponse().getContentAsString(), "$.accessToken"));
    }

    private String bearer(Session session) {
        return "Bearer " + session.token();
    }

    private record Session(String token) {
    }
}
