package com.kainazi.one.order;

/**
 * CSV cell encoding with spreadsheet formula-injection protection for untrusted text.
 *
 * <p>Values that look like formulas (after optional leading whitespace) are prefixed with a single
 * quote so spreadsheet apps treat them as text. Quoting/escaping for commas, quotes, and newlines
 * is applied independently.
 */
public final class CsvExport {

    private CsvExport() {
    }

    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        String cell = value;
        if (looksLikeFormula(cell)) {
            cell = "'" + cell;
        }
        boolean needsQuotes = false;
        for (int i = 0; i < cell.length(); i++) {
            char c = cell.charAt(i);
            if (c == '"' || c == ',' || c == '\n' || c == '\r') {
                needsQuotes = true;
                break;
            }
        }
        if (!needsQuotes) {
            return cell;
        }
        StringBuilder quoted = new StringBuilder(cell.length() + 8);
        quoted.append('"');
        for (int i = 0; i < cell.length(); i++) {
            char c = cell.charAt(i);
            if (c == '"') {
                quoted.append("\"\"");
            } else {
                quoted.append(c);
            }
        }
        quoted.append('"');
        return quoted.toString();
    }

    static boolean looksLikeFormula(String value) {
        if (value.isEmpty()) {
            return false;
        }
        char first = value.charAt(0);
        if (isFormulaMarker(first)) {
            return true;
        }
        int i = 0;
        while (i < value.length()) {
            char c = value.charAt(i);
            if (c == ' ' || c == '\u00A0') {
                i++;
                continue;
            }
            return i > 0 && isFormulaMarker(c);
        }
        return false;
    }

    private static boolean isFormulaMarker(char c) {
        return c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r';
    }
}
