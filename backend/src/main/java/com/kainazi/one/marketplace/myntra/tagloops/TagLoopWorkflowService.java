package com.kainazi.one.marketplace.myntra.tagloops;

import com.kainazi.one.channel.ChannelConnection;
import com.kainazi.one.channel.ChannelConnectionService;
import com.kainazi.one.channel.ChannelType;
import com.kainazi.one.marketplace.MarketplaceSyncOperation;
import com.kainazi.one.marketplace.MarketplaceSyncService;
import com.kainazi.one.marketplace.SyncDirection;
import com.kainazi.one.marketplace.SyncOperationType;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopDtos.AssignRequest;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopDtos.AuditView;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopDtos.ConfirmRequest;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopDtos.JobView;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopDtos.RowAssignment;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopDtos.RowView;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopDtos.TemplateView;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopSequenceService.ProposedAssignment;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopWorkbookIO.ParsedSource;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopWorkbookIO.ParsedTemplate;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopWorkbookIO.SourceRow;
import com.kainazi.one.shipping.storage.LabelStorage;
import com.kainazi.one.tenancy.TenantContext;
import com.kainazi.one.web.ApiException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class TagLoopWorkflowService {

    private static final long MAX_UPLOAD_BYTES = 5 * 1024 * 1024;

    private final ChannelConnectionService channels;
    private final TagLoopJobRepository jobs;
    private final TagLoopTemplateRepository templates;
    private final TagLoopRowRepository rows;
    private final TagLoopAssignmentRepository assignments;
    private final TagLoopAuditEventRepository audits;
    private final TagLoopWorkbookIO workbooks;
    private final TagLoopSequenceService sequences;
    private final LabelStorage storage;
    private final MarketplaceSyncService syncs;
    private final ObjectMapper mapper;

    public TagLoopWorkflowService(
            ChannelConnectionService channels,
            TagLoopJobRepository jobs,
            TagLoopTemplateRepository templates,
            TagLoopRowRepository rows,
            TagLoopAssignmentRepository assignments,
            TagLoopAuditEventRepository audits,
            TagLoopWorkbookIO workbooks,
            TagLoopSequenceService sequences,
            LabelStorage storage,
            MarketplaceSyncService syncs,
            ObjectMapper mapper) {
        this.channels = channels;
        this.jobs = jobs;
        this.templates = templates;
        this.rows = rows;
        this.assignments = assignments;
        this.audits = audits;
        this.workbooks = workbooks;
        this.sequences = sequences;
        this.storage = storage;
        this.syncs = syncs;
        this.mapper = mapper;
    }

    @Transactional
    public JobView createJob(UUID connectionId) {
        ChannelConnection connection = requireMyntra(connectionId);
        Instant now = Instant.now();
        TagLoopJob job =
                new TagLoopJob(UUID.randomUUID(), TenantContext.tenantId(), connection.getId(), TenantContext.userId(), now);
        jobs.save(job);
        audit(job, "JOB_CREATED", Map.of());
        return toView(job, List.of(), List.of(), List.of());
    }

    @Transactional(readOnly = true)
    public List<JobView> listJobs(UUID connectionId) {
        requireMyntra(connectionId);
        UUID tenantId = TenantContext.tenantId();
        return jobs.findByTenantIdAndChannelConnectionIdOrderByCreatedAtDesc(tenantId, connectionId).stream()
                .map(job -> toView(job, List.of(), List.of(), List.of()))
                .toList();
    }

    @Transactional(readOnly = true)
    public JobView getJob(UUID connectionId, UUID jobId) {
        TagLoopJob job = requireJob(connectionId, jobId);
        return fullView(job);
    }

    @Transactional
    public JobView importSource(UUID connectionId, UUID jobId, String filename, byte[] bytes) {
        // Job-row FOR UPDATE serializes concurrent import/assign/complete on this job.
        TagLoopJob job = requireJobForUpdate(connectionId, jobId);
        assertMutable(job);
        validateUpload(bytes, filename);
        ParsedSource parsed = workbooks.parseSource(bytes);
        String checksum = sha256(bytes);
        String storageKey = "tagloop-src-" + job.getId().toString().replace("-", "") + ".xlsx";
        storage.store(job.getTenantId(), storageKey, bytes);
        Instant now = Instant.now();
        // Flush+clear delete avoids unique (job_id, source_row_number) clashes on reimport.
        rows.deleteAllForJob(job.getTenantId(), job.getId());
        List<TagLoopRow> created = new ArrayList<>();
        Set<String> seenPackLogs = new HashSet<>();
        for (SourceRow source : parsed.rows()) {
            TagLoopRow row = new TagLoopRow(
                    UUID.randomUUID(),
                    job.getTenantId(),
                    job.getId(),
                    source.excelRowNumber(),
                    source.packLogId(),
                    source.skuCode(),
                    TagLoopRowStatus.PENDING,
                    null,
                    null,
                    writeJson(source.cells()),
                    now);
            if (source.packLogId() == null || source.packLogId().isBlank()) {
                row.markRejected("BLANK_PACK_LOG_ID", "Pack Log ID is blank", now);
            } else if (!seenPackLogs.add(source.packLogId())) {
                row.markRejected("DUPLICATE_PACK_LOG_ID", "Duplicate Pack Log ID in source file", now);
            } else if (source.skuCode() == null || source.skuCode().isBlank()) {
                row.markRejected("BLANK_SKU", "SKU Code is blank", now);
            } else if (!sequences.looksLikeSku(source.skuCode())) {
                row.markRejected("INVALID_SKU", "SKU Code format is not accepted", now);
            } else {
                row.markEligible(now);
            }
            created.add(row);
        }
        rows.saveAll(created);
        job.applySource(
                safeName(filename),
                checksum,
                bytes.length,
                storageKey,
                parsed.sheetName(),
                parsed.layout().headerRowIndex(),
                parsed.layout().packLogCol(),
                parsed.layout().skuCol(),
                created.size(),
                now);
        if (job.getTemplateId() != null) {
            reconcile(job, created, now);
        }
        jobs.save(job);
        audit(
                job,
                "SOURCE_IMPORTED",
                Map.of(
                        "filename", safeName(filename),
                        "checksum", checksum,
                        "rows", created.size(),
                        "priorImportsWithSameChecksum",
                        jobs.findByTenantIdAndChannelConnectionIdAndSourceChecksum(
                                        job.getTenantId(), job.getChannelConnectionId(), checksum)
                                .size()));
        return fullView(job);
    }

    @Transactional
    public JobView uploadTemplate(UUID connectionId, UUID jobId, String filename, byte[] bytes) {
        TagLoopJob job = requireJobForUpdate(connectionId, jobId);
        assertMutable(job);
        validateUpload(bytes, filename);
        ParsedTemplate parsed = workbooks.parseTemplate(bytes);
        String checksum = sha256(bytes);
        Instant now = Instant.now();
        TagLoopTemplate existing = templates
                .findByTenantIdAndChannelConnectionIdAndContentChecksum(
                        job.getTenantId(), job.getChannelConnectionId(), checksum)
                .orElse(null);
        TagLoopTemplate template;
        if (existing != null) {
            template = existing;
        } else {
            for (TagLoopTemplate active :
                    templates.findByTenantIdAndChannelConnectionIdAndActiveTrueOrderByCreatedAtDesc(
                            job.getTenantId(), job.getChannelConnectionId())) {
                if (!active.getHeaderFingerprint().equals(parsed.layout().fingerprint())) {
                    active.deactivate();
                    templates.save(active);
                }
            }
            String storageKey = "tagloop-tpl-" + UUID.randomUUID().toString().replace("-", "") + ".xlsx";
            storage.store(job.getTenantId(), storageKey, bytes);
            template = new TagLoopTemplate(
                    UUID.randomUUID(),
                    job.getTenantId(),
                    job.getChannelConnectionId(),
                    safeName(filename),
                    checksum,
                    bytes.length,
                    storageKey,
                    parsed.layout().fingerprint(),
                    parsed.sheetName(),
                    parsed.layout().headerRowIndex(),
                    parsed.layout().packLogCol(),
                    parsed.layout().skuCol(),
                    parsed.layout().tagLoopCol(),
                    TenantContext.userId(),
                    now);
            templates.save(template);
        }
        if (job.getTemplateHeaderFingerprint() != null
                && !job.getTemplateHeaderFingerprint().equals(template.getHeaderFingerprint())) {
            audit(
                    job,
                    "TEMPLATE_HEADERS_CHANGED",
                    Map.of(
                            "previousFingerprint", job.getTemplateHeaderFingerprint(),
                            "newFingerprint", template.getHeaderFingerprint()));
        }
        job.applyTemplate(template.getId(), template.getContentChecksum(), template.getHeaderFingerprint(), now);
        List<TagLoopRow> jobRows = rows.findByTenantIdAndJobIdOrderBySourceRowNumberAsc(job.getTenantId(), job.getId());
        if (!jobRows.isEmpty()) {
            reconcile(job, jobRows, now);
        }
        jobs.save(job);
        audit(
                job,
                "TEMPLATE_UPLOADED",
                Map.of(
                        "templateId", template.getId().toString(),
                        "checksum", checksum,
                        "headerFingerprint", template.getHeaderFingerprint(),
                        "reused", existing != null));
        return fullView(job);
    }

    @Transactional(readOnly = true)
    public List<TemplateView> listTemplates(UUID connectionId) {
        requireMyntra(connectionId);
        return templates
                .findByTenantIdAndChannelConnectionIdAndActiveTrueOrderByCreatedAtDesc(
                        TenantContext.tenantId(), connectionId)
                .stream()
                .map(this::toTemplateView)
                .toList();
    }

    @Transactional
    public JobView selectTemplate(UUID connectionId, UUID jobId, UUID templateId) {
        TagLoopJob job = requireJobForUpdate(connectionId, jobId);
        assertMutable(job);
        TagLoopTemplate template = templates
                .findByIdAndTenantIdAndChannelConnectionId(templateId, job.getTenantId(), job.getChannelConnectionId())
                .orElseThrow(() -> new ApiException(404, "Template not found"));
        if (!template.isActive()) {
            throw new ApiException(409, "Template is inactive; upload a current official workbook");
        }
        Instant now = Instant.now();
        job.applyTemplate(template.getId(), template.getContentChecksum(), template.getHeaderFingerprint(), now);
        List<TagLoopRow> jobRows = rows.findByTenantIdAndJobIdOrderBySourceRowNumberAsc(job.getTenantId(), job.getId());
        if (!jobRows.isEmpty()) {
            reconcile(job, jobRows, now);
        }
        jobs.save(job);
        audit(job, "TEMPLATE_SELECTED", Map.of("templateId", templateId.toString()));
        return fullView(job);
    }

    /**
     * Assignment precedence:
     * <ol>
     *   <li>Explicit {@code rowOverrides} in the request (authoritative).</li>
     *   <li>Persisted {@code sellerEdited} assigned values (seller override from a prior assign).</li>
     *   <li>Sequence proposed from the job-level {@code startTagLoop}.</li>
     * </ol>
     * Previously generated values with {@code sellerEdited=false} are not sticky; changing the start
     * value regenerates them.
     */
    @Transactional
    public JobView assign(UUID connectionId, UUID jobId, AssignRequest request) {
        TagLoopJob job = requireJobForUpdate(connectionId, jobId);
        if (job.getStatus() != TagLoopJobStatus.RECONCILED
                && job.getStatus() != TagLoopJobStatus.ASSIGNED
                && job.getStatus() != TagLoopJobStatus.GENERATED
                && job.getStatus() != TagLoopJobStatus.REUPLOAD_VALIDATED) {
            throw new ApiException(409, "Reconcile source and template before assigning Tag Loops");
        }
        Instant now = Instant.now();
        List<TagLoopRow> jobRows = rows.findByTenantIdAndJobIdOrderBySourceRowNumberAsc(job.getTenantId(), job.getId());
        List<TagLoopRow> eligible = jobRows.stream()
                .filter(r -> r.getRowStatus() == TagLoopRowStatus.ELIGIBLE
                        || r.getRowStatus() == TagLoopRowStatus.WARNING
                        || r.getRowStatus() == TagLoopRowStatus.ASSIGNED)
                .toList();
        if (eligible.isEmpty()) {
            throw new ApiException(400, "No eligible rows to assign");
        }
        // Validate overrides before any row mutation or generated-artifact clear (F-15).
        Map<UUID, String> overrides = validatedRowOverrides(request.rowOverrides(), jobRows, eligible);
        List<ProposedAssignment> proposed = sequences.propose(request.startTagLoop(), eligible.size());
        Set<String> usedInJob = new HashSet<>();
        List<String> assignedValues = new ArrayList<>();
        for (int i = 0; i < eligible.size(); i++) {
            TagLoopRow row = eligible.get(i);
            String proposedValue = proposed.get(i).value();
            String value;
            boolean edited;
            if (overrides.containsKey(row.getId())) {
                value = overrides.get(row.getId());
                edited = !Objects.equals(value, proposedValue);
            } else if (row.isSellerEdited() && row.getAssignedTagLoop() != null) {
                value = row.getAssignedTagLoop();
                edited = true;
            } else {
                value = proposedValue;
                edited = false;
            }
            if (!usedInJob.add(value)) {
                throw new ApiException(409, "Duplicate Tag Loop assignment in this job: " + value);
            }
            if (assignments.existsByTenantIdAndChannelConnectionIdAndTagLoopValue(
                    job.getTenantId(), job.getChannelConnectionId(), value)) {
                throw new ApiException(409, "Tag Loop already reserved for this connection: " + value);
            }
            row.assign(proposedValue, value, edited, now);
            assignedValues.add(value);
        }
        rows.saveAll(eligible);
        job.applyAssignment(request.startTagLoop().trim(), now);
        jobs.save(job);
        audit(
                job,
                "SEQUENCE_ASSIGNED",
                Map.of(
                        "startTagLoop", request.startTagLoop().trim(),
                        "rule", TagLoopSequenceService.RULE_SELLER_CONFIRMED_CONSECUTIVE,
                        "count", assignedValues.size(),
                        "continuityWarnings", sequences.continuityWarnings(assignedValues)));
        return fullView(job);
    }

    @Transactional
    public JobView generate(UUID connectionId, UUID jobId) {
        TagLoopJob job = requireJobForUpdate(connectionId, jobId);
        if (job.getStatus() != TagLoopJobStatus.ASSIGNED
                && job.getStatus() != TagLoopJobStatus.GENERATED
                && job.getStatus() != TagLoopJobStatus.REUPLOAD_VALIDATED) {
            throw new ApiException(409, "Confirm Tag Loop assignments before generating the workbook");
        }
        if (job.getTemplateId() == null) {
            throw new ApiException(409, "Template is required");
        }
        TagLoopTemplate template = templates
                .findByIdAndTenantIdAndChannelConnectionId(
                        job.getTemplateId(), job.getTenantId(), job.getChannelConnectionId())
                .orElseThrow(() -> new ApiException(404, "Template not found"));
        byte[] templateBytes = storage.load(job.getTenantId(), template.getStorageKey());
        List<TagLoopRow> assigned = rows.findByTenantIdAndJobIdOrderBySourceRowNumberAsc(job.getTenantId(), job.getId())
                .stream()
                .filter(r -> r.getRowStatus() == TagLoopRowStatus.ASSIGNED
                        || (r.getRowStatus() == TagLoopRowStatus.WARNING && r.getAssignedTagLoop() != null))
                .toList();
        if (assigned.isEmpty()) {
            throw new ApiException(400, "No assigned rows to generate");
        }
        for (TagLoopRow row : assigned) {
            if (assignments.existsByTenantIdAndChannelConnectionIdAndTagLoopValue(
                    job.getTenantId(), job.getChannelConnectionId(), row.getAssignedTagLoop())) {
                throw new ApiException(
                        409, "Tag Loop already reserved for this connection: " + row.getAssignedTagLoop());
            }
        }
        List<SourceRow> sourceRows = new ArrayList<>();
        List<String> tags = new ArrayList<>();
        for (TagLoopRow row : assigned) {
            Map<String, String> cells = readCells(row.getSourceCellsJson());
            sourceRows.add(new SourceRow(row.getSourceRowNumber(), row.getPackLogId(), row.getSkuCode(), cells));
            tags.add(row.getAssignedTagLoop());
        }
        ParsedTemplate parsedTemplate = workbooks.parseTemplate(templateBytes);
        if (!parsedTemplate.layout().fingerprint().equals(template.getHeaderFingerprint())) {
            throw new ApiException(409, "Stored template headers changed; upload the current official template");
        }
        var layout = parsedTemplate.layout();

        ChannelConnection connection = channels.requireOwnedEntity(job.getChannelConnectionId());
        // Idempotency must change after reassignment so regenerate is allowed (same job id alone would
        // reuse a SUCCEEDED sync op and 409 in complete).
        String generateKey = "tag-loop-generate:"
                + job.getId()
                + ":"
                + (job.getUpdatedAt() == null ? "0" : Long.toString(job.getUpdatedAt().toEpochMilli()));
        MarketplaceSyncOperation sync = syncs.begin(
                connection,
                SyncOperationType.TAG_LOOP_WORKBOOK,
                SyncDirection.OUTBOUND,
                generateKey,
                job.getId().toString());
        return syncs.complete(
                sync,
                attempt -> {
                    byte[] generated = workbooks.generateFromTemplate(templateBytes, layout, sourceRows, tags);
                    String checksum = sha256(generated);
                    String storageKey = "tagloop-out-" + job.getId().toString().replace("-", "") + ".xlsx";
                    storage.store(job.getTenantId(), storageKey, generated);
                    Instant now = Instant.now();
                    job.applyGenerated(storageKey, checksum, generated.length, now);
                    jobs.save(job);
                    audit(
                            job,
                            "WORKBOOK_GENERATED",
                            Map.of(
                                    "checksum", checksum,
                                    "byteSize", generated.length,
                                    "templateChecksum", template.getContentChecksum(),
                                    "rowCount", assigned.size()));
                    return fullView(job);
                },
                view -> "generated rows=" + view.eligibleRowCount() + " checksum=" + view.generatedChecksum());
    }

    @Transactional(readOnly = true)
    public byte[] downloadGenerated(UUID connectionId, UUID jobId) {
        TagLoopJob job = requireJob(connectionId, jobId);
        if (!TagLoopJobStatusTransitions.canDownloadGenerated(job.getStatus())
                || job.getGeneratedStorageKey() == null) {
            throw new ApiException(404, "Generated workbook is not available");
        }
        return storage.load(job.getTenantId(), job.getGeneratedStorageKey());
    }

    @Transactional
    public JobView validateReupload(UUID connectionId, UUID jobId, String filename, byte[] bytes) {
        TagLoopJob job = requireJobForUpdate(connectionId, jobId);
        if (TagLoopJobStatusTransitions.isTerminal(job.getStatus())) {
            throw new ApiException(409, "Completed jobs cannot be reopened for re-upload");
        }
        if (job.getStatus() != TagLoopJobStatus.GENERATED && job.getStatus() != TagLoopJobStatus.REUPLOAD_VALIDATED) {
            throw new ApiException(409, "Generate a workbook before validating a re-upload");
        }
        if (job.getTemplateId() == null || job.getGeneratedStorageKey() == null) {
            throw new ApiException(409, "Missing generated workbook or template");
        }
        validateUpload(bytes, filename);
        TagLoopTemplate template = templates
                .findByIdAndTenantIdAndChannelConnectionId(
                        job.getTemplateId(), job.getTenantId(), job.getChannelConnectionId())
                .orElseThrow(() -> new ApiException(404, "Template not found"));
        List<Map<String, String>> uploaded;
        boolean headersMatch = true;
        List<String> differences = new ArrayList<>();
        try {
            uploaded = workbooks.readDataRows(
                    bytes,
                    new TagLoopColumnMapper.ColumnLayout(
                            template.getHeaderRowIndex(),
                            template.getPackLogCol(),
                            template.getSkuCol(),
                            template.getTagLoopCol(),
                            List.of(),
                            template.getHeaderFingerprint()));
        } catch (ApiException ex) {
            headersMatch = false;
            uploaded = List.of();
            differences.add(ex.getMessage());
        }
        List<TagLoopRow> assigned = rows.findByTenantIdAndJobIdOrderBySourceRowNumberAsc(job.getTenantId(), job.getId())
                .stream()
                .filter(r -> r.getAssignedTagLoop() != null)
                .toList();
        boolean rowCountMatch = uploaded.size() == assigned.size();
        if (!rowCountMatch) {
            differences.add("Row count differs: generated " + assigned.size() + ", uploaded " + uploaded.size());
        }
        int compared = Math.min(uploaded.size(), assigned.size());
        for (int i = 0; i < compared; i++) {
            TagLoopRow expected = assigned.get(i);
            Map<String, String> actual = uploaded.get(i);
            if (!Objects.equals(expected.getPackLogId(), actual.get("packLogId"))
                    || !Objects.equals(expected.getSkuCode(), actual.get("skuCode"))
                    || !Objects.equals(expected.getAssignedTagLoop(), actual.get("tagLoop"))) {
                differences.add("Row " + (i + 1) + " differs (packLogId/sku/tagLoop)");
            }
        }
        boolean valuesMatch = headersMatch && rowCountMatch && differences.isEmpty();
        String checksum = sha256(bytes);
        String storageKey = "tagloop-re-" + job.getId().toString().replace("-", "") + ".xlsx";
        storage.store(job.getTenantId(), storageKey, bytes);
        Instant now = Instant.now();
        // Failed match keeps GENERATED (or prior status) and sets reuploadMatch=false → completion blocked.
        job.applyReupload(storageKey, checksum, valuesMatch, now);
        jobs.save(job);
        audit(
                job,
                valuesMatch ? "REUPLOAD_VALIDATED" : "REUPLOAD_VALIDATION_FAILED",
                Map.of(
                        "filename", safeName(filename),
                        "checksum", checksum,
                        "match", valuesMatch,
                        "differences", differences));
        return fullView(job);
    }

    @Transactional
    public JobView complete(UUID connectionId, UUID jobId, ConfirmRequest request) {
        TagLoopJob job = requireJobForUpdate(connectionId, jobId);
        if (job.getStatus() == TagLoopJobStatus.COMPLETED) {
            throw new ApiException(409, "Job is already completed");
        }
        if (job.getStatus() != TagLoopJobStatus.GENERATED && job.getStatus() != TagLoopJobStatus.REUPLOAD_VALIDATED) {
            throw new ApiException(409, "Generate (and optionally validate) the workbook before completing");
        }
        if (Boolean.FALSE.equals(job.getReuploadMatch())) {
            throw new ApiException(
                    409, "Re-upload validation failed; upload a matching workbook before completing");
        }
        if (job.getStatus() == TagLoopJobStatus.REUPLOAD_VALIDATED && !Boolean.TRUE.equals(job.getReuploadMatch())) {
            throw new ApiException(409, "Accepted re-upload version is required before completing");
        }
        if (request == null || !Boolean.TRUE.equals(request.confirmPortalUploadReminder())) {
            throw new ApiException(
                    400, "Confirm that the final Myntra portal upload remains a manual seller action");
        }
        Instant now = Instant.now();
        List<TagLoopRow> assigned = rows.findByTenantIdAndJobIdOrderBySourceRowNumberAsc(job.getTenantId(), job.getId())
                .stream()
                .filter(r -> r.getAssignedTagLoop() != null)
                .toList();
        for (TagLoopRow row : assigned) {
            if (assignments.existsByTenantIdAndChannelConnectionIdAndTagLoopValue(
                    job.getTenantId(), job.getChannelConnectionId(), row.getAssignedTagLoop())) {
                throw new ApiException(
                        409, "Tag Loop already reserved for this connection: " + row.getAssignedTagLoop());
            }
        }
        List<TagLoopAssignment> toSave = new ArrayList<>();
        for (TagLoopRow row : assigned) {
            toSave.add(new TagLoopAssignment(
                    UUID.randomUUID(),
                    job.getTenantId(),
                    job.getChannelConnectionId(),
                    row.getAssignedTagLoop(),
                    row.getPackLogId(),
                    job.getId(),
                    row.getId(),
                    now,
                    TenantContext.userId()));
        }
        try {
            assignments.saveAll(toSave);
            jobs.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(409, "One or more Tag Loop values were reserved by another job");
        }
        job.markCompleted(TenantContext.userId(), now);
        jobs.save(job);
        audit(
                job,
                "JOB_COMPLETED",
                Map.of(
                        "reservedValues", toSave.size(),
                        "manualPortalUpload", true));
        return fullView(job);
    }

    private void reconcile(TagLoopJob job, List<TagLoopRow> jobRows, Instant now) {
        int eligible = 0;
        int rejected = 0;
        int warnings = 0;
        Set<String> packLogs = new HashSet<>();
        for (TagLoopRow row : jobRows) {
            if (row.getRowStatus() == TagLoopRowStatus.EXCLUDED) {
                continue;
            }
            if (row.getPackLogId() == null || row.getPackLogId().isBlank()) {
                row.markRejected("BLANK_PACK_LOG_ID", "Pack Log ID is blank", now);
                rejected++;
                continue;
            }
            if (!packLogs.add(row.getPackLogId())) {
                row.markRejected("DUPLICATE_PACK_LOG_ID", "Duplicate Pack Log ID in source file", now);
                rejected++;
                continue;
            }
            if (row.getSkuCode() == null || row.getSkuCode().isBlank()) {
                row.markRejected("BLANK_SKU", "SKU Code is blank", now);
                rejected++;
                continue;
            }
            if (!sequences.looksLikeSku(row.getSkuCode())) {
                row.markRejected("INVALID_SKU", "SKU Code format is not accepted", now);
                rejected++;
                continue;
            }
            boolean previouslyProcessed = assignments.existsByTenantIdAndChannelConnectionIdAndPackLogId(
                    job.getTenantId(), job.getChannelConnectionId(), row.getPackLogId());
            if (previouslyProcessed) {
                row.markWarning("PREVIOUSLY_PROCESSED_PACK_LOG", "Pack Log ID appeared in a completed job", now);
                warnings++;
                eligible++;
            } else {
                row.markEligible(now);
                eligible++;
            }
        }
        rows.saveAll(jobRows);
        job.applyReconcileCounts(eligible, rejected, warnings, now);
    }

    /**
     * Validates request overrides before assignment mutates rows or clears generated artifacts (F-15).
     * Bean Validation already enforces non-null entries, non-blank tagLoop, and max length 120; this
     * rejects unknown/ineligible row ids and duplicate row ids in the payload.
     */
    private Map<UUID, String> validatedRowOverrides(
            List<RowAssignment> rowOverrides, List<TagLoopRow> jobRows, List<TagLoopRow> eligible) {
        if (rowOverrides == null || rowOverrides.isEmpty()) {
            return Map.of();
        }
        Map<UUID, TagLoopRow> byId = new HashMap<>();
        for (TagLoopRow row : jobRows) {
            byId.put(row.getId(), row);
        }
        Set<UUID> eligibleIds = new HashSet<>();
        for (TagLoopRow row : eligible) {
            eligibleIds.add(row.getId());
        }
        Set<UUID> seen = new HashSet<>();
        Map<UUID, String> overrides = new LinkedHashMap<>();
        for (RowAssignment override : rowOverrides) {
            if (override == null) {
                throw new ApiException(400, "rowOverrides entries must not be null");
            }
            if (override.rowId() == null) {
                throw new ApiException(400, "rowOverrides.rowId is required");
            }
            if (!seen.add(override.rowId())) {
                throw new ApiException(400, "Duplicate rowOverrides.rowId: " + override.rowId());
            }
            TagLoopRow row = byId.get(override.rowId());
            if (row == null) {
                throw new ApiException(400, "Unknown rowOverrides.rowId: " + override.rowId());
            }
            if (!eligibleIds.contains(row.getId())) {
                throw new ApiException(400, "Row is not eligible for Tag Loop assignment: " + override.rowId());
            }
            if (override.tagLoop() == null) {
                throw new ApiException(400, "rowOverrides.tagLoop is required");
            }
            String value = override.tagLoop().trim();
            if (value.isEmpty()) {
                throw new ApiException(400, "rowOverrides.tagLoop must not be blank");
            }
            if (value.length() > 120) {
                throw new ApiException(400, "rowOverrides.tagLoop must be at most 120 characters");
            }
            overrides.put(override.rowId(), value);
        }
        return overrides;
    }

    private ChannelConnection requireMyntra(UUID connectionId) {
        ChannelConnection connection = channels.requireOwnedEntity(connectionId);
        if (connection.getChannelType() != ChannelType.MYNTRA) {
            throw new ApiException(400, "Connection is not a Myntra channel");
        }
        return connection;
    }

    private TagLoopJob requireJob(UUID connectionId, UUID jobId) {
        requireMyntra(connectionId);
        return jobs.findByIdAndTenantIdAndChannelConnectionId(jobId, TenantContext.tenantId(), connectionId)
                .orElseThrow(() -> new ApiException(404, "Tag Loop job not found"));
    }

    /** Tenant-scoped pessimistic lock held for the remainder of the mutating transaction. */
    private TagLoopJob requireJobForUpdate(UUID connectionId, UUID jobId) {
        requireMyntra(connectionId);
        return jobs.findByIdAndTenantIdAndChannelConnectionIdForUpdate(
                        jobId, TenantContext.tenantId(), connectionId)
                .orElseThrow(() -> new ApiException(404, "Tag Loop job not found"));
    }

    private void assertMutable(TagLoopJob job) {
        if (TagLoopJobStatusTransitions.isTerminal(job.getStatus())) {
            throw new ApiException(409, "Job is closed");
        }
    }

    private void validateUpload(byte[] bytes, String filename) {
        if (bytes == null || bytes.length == 0) {
            throw new ApiException(400, "File is empty");
        }
        if (bytes.length > MAX_UPLOAD_BYTES) {
            throw new ApiException(413, "File exceeds the 5 MB upload limit");
        }
        String name = filename == null ? "" : filename.toLowerCase();
        if (!name.endsWith(".xlsx")) {
            throw new ApiException(400, "Only .xlsx files are supported");
        }
    }

    private void audit(TagLoopJob job, String type, Map<String, Object> detail) {
        audits.save(new TagLoopAuditEvent(
                UUID.randomUUID(),
                job.getTenantId(),
                job.getChannelConnectionId(),
                job.getId(),
                type,
                TenantContext.userId(),
                writeJson(detail),
                Instant.now()));
    }

    private JobView fullView(TagLoopJob job) {
        List<TagLoopRow> jobRows =
                rows.findByTenantIdAndJobIdOrderBySourceRowNumberAsc(job.getTenantId(), job.getId());
        List<TagLoopAuditEvent> events =
                audits.findByTenantIdAndJobIdOrderByCreatedAtAsc(job.getTenantId(), job.getId());
        List<String> assigned = jobRows.stream()
                .map(TagLoopRow::getAssignedTagLoop)
                .filter(Objects::nonNull)
                .toList();
        return toView(job, jobRows, events, sequences.continuityWarnings(assigned));
    }

    private JobView toView(
            TagLoopJob job, List<TagLoopRow> jobRows, List<TagLoopAuditEvent> events, List<String> continuityWarnings) {
        return new JobView(
                job.getId(),
                job.getChannelConnectionId(),
                job.getStatus(),
                job.getSourceFilename(),
                job.getSourceChecksum(),
                job.getSourceByteSize(),
                job.getTemplateId(),
                job.getTemplateChecksum(),
                job.getTemplateHeaderFingerprint(),
                job.getStartTagLoop(),
                job.getSequenceRule(),
                job.getGeneratedChecksum(),
                job.getGeneratedByteSize(),
                job.getReuploadChecksum(),
                job.getReuploadMatch(),
                job.getSourceRowCount(),
                job.getEligibleRowCount(),
                job.getRejectedRowCount(),
                job.getWarningCount(),
                continuityWarnings,
                jobRows.stream().map(this::toRowView).toList(),
                events.stream().map(this::toAuditView).toList(),
                job.getCreatedAt(),
                job.getUpdatedAt(),
                job.getCompletedAt());
    }

    private RowView toRowView(TagLoopRow row) {
        return new RowView(
                row.getId(),
                row.getSourceRowNumber(),
                row.getPackLogId(),
                row.getSkuCode(),
                row.getProposedTagLoop(),
                row.getAssignedTagLoop(),
                row.getRowStatus(),
                row.getIssueCode(),
                row.getIssueMessage(),
                row.isSellerEdited());
    }

    private AuditView toAuditView(TagLoopAuditEvent event) {
        return new AuditView(
                event.getId(), event.getEventType(), event.getActorUserId(), event.getDetailJson(), event.getCreatedAt());
    }

    private TemplateView toTemplateView(TagLoopTemplate template) {
        return new TemplateView(
                template.getId(),
                template.getOriginalFilename(),
                template.getContentChecksum(),
                template.getByteSize(),
                template.getHeaderFingerprint(),
                template.getSheetName(),
                template.isActive(),
                template.getCreatedAt());
    }

    private String writeJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception ex) {
            return "{}";
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> readCells(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return mapper.readValue(json, LinkedHashMap.class);
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (Exception ex) {
            throw new ApiException(500, "Could not checksum workbook");
        }
    }

    private static String safeName(String filename) {
        if (filename == null || filename.isBlank()) {
            return "upload.xlsx";
        }
        String base = filename.replace("\\", "/");
        int slash = base.lastIndexOf('/');
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        return base.length() > 255 ? base.substring(0, 255) : base;
    }
}
