package com.kainazi.one.marketplace.myntra.tagloops;

import com.kainazi.one.web.ApiException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * Isolated Tag Loop assignment engine.
 *
 * <p><b>Verified Myntra API contract:</b> none. Mockify/PPMP workbook rows do not define Tag Loop
 * formatting, roll limits, or portal upload semantics.
 *
 * <p><b>Seller-confirmed preview rule implemented here:</b> from a seller-supplied starting value,
 * propose one consecutive value per eligible row in source order. When the start value ends with a
 * digit run (optionally zero-padded), that run increments by 1 while preserving prefix, padding
 * width, and suffix. Otherwise the start must be a plain integer string and increments as a
 * decimal integer.
 *
 * <p>Observed warehouse practice often uses {@code MP…} plastic tags and prefers contiguous
 * sequences for portal bulk upload, but those observations are <em>not</em> treated as a verified
 * contract — the seller confirms the start value and may edit any proposed cell before generation.
 */
@Service
public class TagLoopSequenceService {

    public static final String RULE_SELLER_CONFIRMED_CONSECUTIVE = "SELLER_CONFIRMED_CONSECUTIVE";

    private static final Pattern TRAILING_DIGITS = Pattern.compile("^(.*?)(\\d+)([^0-9]*)$");

    public record SequencePattern(String prefix, BigInteger startNumber, int digitWidth, String suffix, boolean plainInteger) {
    }

    public record ProposedAssignment(String value, int index) {
    }

    public SequencePattern parseStart(String startTagLoop) {
        if (startTagLoop == null || startTagLoop.isBlank()) {
            throw new ApiException(400, "Starting Tag Loop value is required");
        }
        String start = startTagLoop.trim();
        if (start.length() > 120) {
            throw new ApiException(400, "Starting Tag Loop value is too long");
        }
        if (start.chars().allMatch(Character::isDigit)) {
            return new SequencePattern("", new BigInteger(start), start.length(), "", true);
        }
        Matcher matcher = TRAILING_DIGITS.matcher(start);
        if (!matcher.matches()) {
            throw new ApiException(
                    400,
                    "Starting Tag Loop must be numeric or end with a digit run that can be incremented");
        }
        String prefix = matcher.group(1);
        String digits = matcher.group(2);
        String suffix = matcher.group(3);
        return new SequencePattern(prefix, new BigInteger(digits), digits.length(), suffix, false);
    }

    public String format(SequencePattern pattern, BigInteger number) {
        String digits = number.toString();
        if (digits.length() < pattern.digitWidth()) {
            digits = "0".repeat(pattern.digitWidth() - digits.length()) + digits;
        }
        return pattern.prefix() + digits + pattern.suffix();
    }

    public List<ProposedAssignment> propose(String startTagLoop, int count) {
        if (count < 0) {
            throw new ApiException(400, "Row count cannot be negative");
        }
        if (count == 0) {
            return List.of();
        }
        SequencePattern pattern = parseStart(startTagLoop);
        List<ProposedAssignment> out = new ArrayList<>(count);
        BigInteger current = pattern.startNumber();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < count; i++) {
            String value = format(pattern, current);
            if (!seen.add(value)) {
                throw new ApiException(409, "Proposed Tag Loop sequence produced a duplicate value");
            }
            out.add(new ProposedAssignment(value, i));
            current = current.add(BigInteger.ONE);
        }
        return out;
    }

    public List<String> continuityWarnings(List<String> assignedInOrder) {
        List<String> warnings = new ArrayList<>();
        if (assignedInOrder == null || assignedInOrder.size() < 2) {
            return warnings;
        }
        Set<String> seen = new HashSet<>();
        for (String value : assignedInOrder) {
            if (value == null || value.isBlank()) {
                warnings.add("Blank Tag Loop value in assignment list");
                continue;
            }
            if (!seen.add(value)) {
                warnings.add("Duplicate Tag Loop value: " + value);
            }
        }
        try {
            SequencePattern first = parseStart(assignedInOrder.getFirst());
            for (int i = 1; i < assignedInOrder.size(); i++) {
                String expected = format(first, first.startNumber().add(BigInteger.valueOf(i)));
                String actual = assignedInOrder.get(i);
                if (!Objects.equals(expected, actual)) {
                    warnings.add(
                            "Sequence is not contiguous after index "
                                    + (i - 1)
                                    + " (expected "
                                    + expected
                                    + ", found "
                                    + actual
                                    + "). Myntra portal bulk upload has been observed to reject non-sequential sheets; confirm before upload.");
                    break;
                }
            }
        } catch (ApiException ex) {
            warnings.add("Could not verify contiguity from the first assigned value: " + ex.getMessage());
        }
        return warnings;
    }

    public boolean looksLikeSku(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        String v = value.trim();
        return v.length() <= 160 && !v.toLowerCase(Locale.ROOT).contains("\n");
    }
}
