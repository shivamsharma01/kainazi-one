package com.kainazi.one.marketplace.myntra.tagloops;

import com.kainazi.one.web.ApiException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Explicit Tag Loop job lifecycle. {@code COMPLETED} and {@code FAILED} are terminal.
 * {@code FAILED} / row {@code EXCLUDED} are reserved in the schema but unused by current APIs.
 */
public final class TagLoopJobStatusTransitions {

    private static final Map<TagLoopJobStatus, Set<TagLoopJobStatus>> ALLOWED = new EnumMap<>(TagLoopJobStatus.class);

    static {
        ALLOWED.put(
                TagLoopJobStatus.CREATED,
                EnumSet.of(TagLoopJobStatus.SOURCE_LOADED, TagLoopJobStatus.TEMPLATE_READY, TagLoopJobStatus.FAILED));
        ALLOWED.put(
                TagLoopJobStatus.SOURCE_LOADED,
                EnumSet.of(
                        TagLoopJobStatus.SOURCE_LOADED,
                        TagLoopJobStatus.TEMPLATE_READY,
                        TagLoopJobStatus.RECONCILED,
                        TagLoopJobStatus.FAILED));
        ALLOWED.put(
                TagLoopJobStatus.TEMPLATE_READY,
                EnumSet.of(
                        TagLoopJobStatus.SOURCE_LOADED,
                        TagLoopJobStatus.TEMPLATE_READY,
                        TagLoopJobStatus.RECONCILED,
                        TagLoopJobStatus.FAILED));
        ALLOWED.put(
                TagLoopJobStatus.RECONCILED,
                EnumSet.of(
                        TagLoopJobStatus.SOURCE_LOADED,
                        TagLoopJobStatus.TEMPLATE_READY,
                        TagLoopJobStatus.RECONCILED,
                        TagLoopJobStatus.ASSIGNED,
                        TagLoopJobStatus.FAILED));
        ALLOWED.put(
                TagLoopJobStatus.ASSIGNED,
                EnumSet.of(
                        TagLoopJobStatus.SOURCE_LOADED,
                        TagLoopJobStatus.TEMPLATE_READY,
                        TagLoopJobStatus.RECONCILED,
                        TagLoopJobStatus.ASSIGNED,
                        TagLoopJobStatus.GENERATED,
                        TagLoopJobStatus.FAILED));
        ALLOWED.put(
                TagLoopJobStatus.GENERATED,
                EnumSet.of(
                        TagLoopJobStatus.SOURCE_LOADED,
                        TagLoopJobStatus.TEMPLATE_READY,
                        TagLoopJobStatus.RECONCILED,
                        TagLoopJobStatus.ASSIGNED,
                        TagLoopJobStatus.GENERATED,
                        TagLoopJobStatus.REUPLOAD_VALIDATED,
                        TagLoopJobStatus.COMPLETED,
                        TagLoopJobStatus.FAILED));
        ALLOWED.put(
                TagLoopJobStatus.REUPLOAD_VALIDATED,
                EnumSet.of(
                        TagLoopJobStatus.SOURCE_LOADED,
                        TagLoopJobStatus.TEMPLATE_READY,
                        TagLoopJobStatus.RECONCILED,
                        TagLoopJobStatus.ASSIGNED,
                        TagLoopJobStatus.GENERATED,
                        TagLoopJobStatus.REUPLOAD_VALIDATED,
                        TagLoopJobStatus.COMPLETED,
                        TagLoopJobStatus.FAILED));
        ALLOWED.put(TagLoopJobStatus.COMPLETED, EnumSet.noneOf(TagLoopJobStatus.class));
        ALLOWED.put(TagLoopJobStatus.FAILED, EnumSet.noneOf(TagLoopJobStatus.class));
    }

    private TagLoopJobStatusTransitions() {
    }

    public static void requireAllowed(TagLoopJobStatus from, TagLoopJobStatus to) {
        Set<TagLoopJobStatus> allowed = ALLOWED.getOrDefault(from, EnumSet.noneOf(TagLoopJobStatus.class));
        if (!allowed.contains(to)) {
            throw new ApiException(409, "Cannot transition Tag Loop job from " + from + " to " + to);
        }
    }

    public static boolean isTerminal(TagLoopJobStatus status) {
        return status == TagLoopJobStatus.COMPLETED || status == TagLoopJobStatus.FAILED;
    }

    public static boolean canDownloadGenerated(TagLoopJobStatus status) {
        return status == TagLoopJobStatus.GENERATED
                || status == TagLoopJobStatus.REUPLOAD_VALIDATED
                || status == TagLoopJobStatus.COMPLETED;
    }
}
