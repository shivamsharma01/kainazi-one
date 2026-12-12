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

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class TagLoopFlowTest {

    @Container
    @ServiceConnection
    static MySQLContainer mysql = new MySQLContainer("mysql:8.4");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void fullWorkbookWorkflowWithTenantIsolationAndReuseGuard() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Session seller = register("Tag A " + suffix, "owner-tag-" + suffix + "@tag.test");
        Session other = register("Tag B " + suffix, "owner-tag-b-" + suffix + "@tag.test");
        String connectionId = createActiveChannel(seller, "MYNTRA", "Myntra Tag " + suffix, "TAG-" + suffix);
        String otherConnection = createActiveChannel(other, "MYNTRA", "Other Tag " + suffix, "TAGO-" + suffix);

        MvcResult created = mockMvc.perform(post("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andReturn();
        String jobId = JsonPath.read(created.getResponse().getContentAsString(), "$.id");

        mockMvc.perform(get("/api/marketplace/myntra/connections/" + otherConnection + "/tag-loops/jobs/" + jobId)
                        .header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());

        byte[] source = workbook(
                List.of("Pack Log ID", "SKU Code"),
                List.of(List.of("PL-1", "SKU-A"), List.of("PL-2", "SKU-B"), List.of("PL-1", "SKU-DUP")));
        byte[] template = workbook(List.of("Pack Log ID", "SKU Code", "Tag Loop"), List.of());

        mockMvc.perform(multipart("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs/" + jobId + "/source")
                        .file(new MockMultipartFile("file", "pack-log.xlsx", XLSX, source))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SOURCE_LOADED"))
                .andExpect(jsonPath("$.sourceRowCount").value(3))
                .andExpect(jsonPath("$.rows[?(@.packLogId=='PL-1' && @.rowStatus=='REJECTED')]").isNotEmpty());

        mockMvc.perform(multipart("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs/" + jobId + "/template")
                        .file(new MockMultipartFile("file", "tag-template.xlsx", XLSX, template))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECONCILED"))
                .andExpect(jsonPath("$.eligibleRowCount").value(2))
                .andExpect(jsonPath("$.rejectedRowCount").value(1));

        mockMvc.perform(post("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs/" + jobId + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTagLoop\":\"MP00010\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP00010')]").isNotEmpty())
                .andExpect(jsonPath("$.rows[?(@.assignedTagLoop=='MP00011')]").isNotEmpty());

        mockMvc.perform(post("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs/" + jobId + "/generate")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("GENERATED"))
                .andExpect(jsonPath("$.generatedChecksum").isNotEmpty());

        MvcResult download = mockMvc.perform(get("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs/"
                                + jobId
                                + "/download")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andReturn();
        byte[] generated = download.getResponse().getContentAsByteArray();
        assertThat(generated.length).isGreaterThan(100);

        mockMvc.perform(multipart("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs/" + jobId + "/reupload")
                        .file(new MockMultipartFile("file", "edited.xlsx", XLSX, generated))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REUPLOAD_VALIDATED"))
                .andExpect(jsonPath("$.reuploadMatch").value(true));

        mockMvc.perform(post("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs/" + jobId + "/complete")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmPortalUploadReminder\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Second job cannot reserve the same Tag Loop values.
        MvcResult created2 = mockMvc.perform(post("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk())
                .andReturn();
        String job2 = JsonPath.read(created2.getResponse().getContentAsString(), "$.id");
        byte[] source2 = workbook(List.of("Pack Log ID", "SKU Code"), List.of(List.of("PL-9", "SKU-Z")));
        mockMvc.perform(multipart("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs/" + job2 + "/source")
                        .file(new MockMultipartFile("file", "pack-log-2.xlsx", XLSX, source2))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk());
        mockMvc.perform(multipart("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs/" + job2 + "/template")
                        .file(new MockMultipartFile("file", "tag-template.xlsx", XLSX, template))
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs/" + job2 + "/assign")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startTagLoop\":\"MP00010\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[0].issueCode").value("PREVIOUSLY_ASSIGNED"));
        mockMvc.perform(post("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs/" + job2 + "/generate")
                        .header("Authorization", bearer(seller)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/marketplace/myntra/connections/" + connectionId + "/tag-loops/jobs/" + job2 + "/complete")
                        .header("Authorization", bearer(seller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirmPortalUploadReminder\":true}"))
                .andExpect(status().isConflict());
    }

    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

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
        return new Session(JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.user.tenantId"));
    }

    private String bearer(Session session) {
        return "Bearer " + session.token();
    }

    private record Session(String token, String tenantId) {
    }
}
