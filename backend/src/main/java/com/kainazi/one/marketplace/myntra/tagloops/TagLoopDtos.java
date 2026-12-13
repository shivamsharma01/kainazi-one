package com.kainazi.one.marketplace.myntra.tagloops;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class TagLoopDtos {

    private TagLoopDtos() {
    }

    public record TemplateView(
            UUID id,
            String originalFilename,
            String contentChecksum,
            long byteSize,
            String headerFingerprint,
            String sheetName,
            boolean active,
            Instant createdAt) {
    }

    public record RowView(
            UUID id,
            int sourceRowNumber,
            String packLogId,
            String skuCode,
            String proposedTagLoop,
            String assignedTagLoop,
            TagLoopRowStatus rowStatus,
            String issueCode,
            String issueMessage,
            boolean sellerEdited) {
    }

    public record AuditView(UUID id, String eventType, UUID actorUserId, String detailJson, Instant createdAt) {
    }

    public record JobView(
            UUID id,
            UUID channelConnectionId,
            TagLoopJobStatus status,
            String sourceFilename,
            String sourceChecksum,
            Long sourceByteSize,
            UUID templateId,
            String templateChecksum,
            String templateHeaderFingerprint,
            String startTagLoop,
            String sequenceRule,
            String generatedChecksum,
            Long generatedByteSize,
            String reuploadChecksum,
            Boolean reuploadMatch,
            int sourceRowCount,
            int eligibleRowCount,
            int rejectedRowCount,
            int warningCount,
            List<String> continuityWarnings,
            List<RowView> rows,
            List<AuditView> audit,
            Instant createdAt,
            Instant updatedAt,
            Instant completedAt) {
    }

    /**
     * Assign Tag Loop values. {@code rowOverrides} is optional (null or empty = sequence only).
     * When present, each entry is cascaded-validated; max length matches
     * {@code myntra_tag_loop_rows.assigned_tag_loop} VARCHAR(120).
     */
    public record AssignRequest(
            @NotBlank @Size(max = 120) String startTagLoop,
            List<@NotNull @Valid RowAssignment> rowOverrides) {
    }

    public record RowAssignment(@NotNull UUID rowId, @NotBlank @Size(max = 120) String tagLoop) {
    }

    public record ConfirmRequest(@NotNull Boolean confirmPortalUploadReminder) {
    }

    public record ReuploadValidation(
            boolean headersMatch,
            boolean rowCountMatch,
            boolean valuesMatchGenerated,
            int comparedRows,
            List<String> differences,
            List<String> warnings) {
    }
}
