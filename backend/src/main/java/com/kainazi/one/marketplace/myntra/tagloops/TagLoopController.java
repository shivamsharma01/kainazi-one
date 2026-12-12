package com.kainazi.one.marketplace.myntra.tagloops;

import com.kainazi.one.marketplace.myntra.tagloops.TagLoopDtos.AssignRequest;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopDtos.ConfirmRequest;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopDtos.JobView;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopDtos.TemplateView;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Bulk Order Tag Loops workbook workflow. File import/generation only — there is no verified Myntra
 * API for Export Pack Log download or Tag Loop portal upload.
 */
@RestController
@RequestMapping("/api/marketplace/myntra/connections/{connectionId}/tag-loops")
public class TagLoopController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final TagLoopWorkflowService workflow;

    public TagLoopController(TagLoopWorkflowService workflow) {
        this.workflow = workflow;
    }

    @PostMapping("/jobs")
    public JobView create(@PathVariable UUID connectionId) {
        return workflow.createJob(connectionId);
    }

    @GetMapping("/jobs")
    public List<JobView> list(@PathVariable UUID connectionId) {
        return workflow.listJobs(connectionId);
    }

    @GetMapping("/jobs/{jobId}")
    public JobView get(@PathVariable UUID connectionId, @PathVariable UUID jobId) {
        return workflow.getJob(connectionId, jobId);
    }

    @PostMapping(path = "/jobs/{jobId}/source", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public JobView importSource(
            @PathVariable UUID connectionId,
            @PathVariable UUID jobId,
            @RequestPart("file") MultipartFile file)
            throws Exception {
        return workflow.importSource(connectionId, jobId, file.getOriginalFilename(), file.getBytes());
    }

    @PostMapping(path = "/jobs/{jobId}/template", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public JobView uploadTemplate(
            @PathVariable UUID connectionId,
            @PathVariable UUID jobId,
            @RequestPart("file") MultipartFile file)
            throws Exception {
        return workflow.uploadTemplate(connectionId, jobId, file.getOriginalFilename(), file.getBytes());
    }

    @GetMapping("/templates")
    public List<TemplateView> templates(@PathVariable UUID connectionId) {
        return workflow.listTemplates(connectionId);
    }

    @PostMapping("/jobs/{jobId}/template/{templateId}/select")
    public JobView selectTemplate(
            @PathVariable UUID connectionId, @PathVariable UUID jobId, @PathVariable UUID templateId) {
        return workflow.selectTemplate(connectionId, jobId, templateId);
    }

    @PostMapping("/jobs/{jobId}/assign")
    public JobView assign(
            @PathVariable UUID connectionId, @PathVariable UUID jobId, @Valid @RequestBody AssignRequest request) {
        return workflow.assign(connectionId, jobId, request);
    }

    @PostMapping("/jobs/{jobId}/generate")
    public JobView generate(@PathVariable UUID connectionId, @PathVariable UUID jobId) {
        return workflow.generate(connectionId, jobId);
    }

    @GetMapping("/jobs/{jobId}/download")
    public ResponseEntity<byte[]> download(@PathVariable UUID connectionId, @PathVariable UUID jobId) {
        byte[] body = workflow.downloadGenerated(connectionId, jobId);
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("bulk-order-tag-loops-" + jobId + ".xlsx")
                                .build()
                                .toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(body);
    }

    @PostMapping(path = "/jobs/{jobId}/reupload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public JobView reupload(
            @PathVariable UUID connectionId,
            @PathVariable UUID jobId,
            @RequestPart("file") MultipartFile file)
            throws Exception {
        return workflow.validateReupload(connectionId, jobId, file.getOriginalFilename(), file.getBytes());
    }

    @PostMapping("/jobs/{jobId}/complete")
    public JobView complete(
            @PathVariable UUID connectionId,
            @PathVariable UUID jobId,
            @Valid @RequestBody ConfirmRequest request) {
        return workflow.complete(connectionId, jobId, request);
    }
}
