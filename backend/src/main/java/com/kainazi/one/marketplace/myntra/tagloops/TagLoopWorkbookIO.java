package com.kainazi.one.marketplace.myntra.tagloops;

import com.kainazi.one.marketplace.myntra.tagloops.TagLoopColumnMapper.ColumnLayout;
import com.kainazi.one.web.ApiException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/** Parse and generate xlsx workbooks while preserving template structure where possible. */
@Component
public class TagLoopWorkbookIO {

    private static final DataFormatter FORMATTER = new DataFormatter(Locale.ROOT);
    private static final int MAX_HEADER_SCAN_ROWS = 15;
    private static final int MAX_ROWS = 20_000;

    public record SourceRow(int excelRowNumber, String packLogId, String skuCode, Map<String, String> cells) {
    }

    public record ParsedSource(String sheetName, ColumnLayout layout, List<SourceRow> rows) {
    }

    public record ParsedTemplate(String sheetName, ColumnLayout layout, byte[] originalBytes) {
    }

    public ParsedSource parseSource(byte[] bytes) {
        try (Workbook workbook = open(bytes)) {
            Sheet sheet = firstSheet(workbook);
            ColumnLayout layout = detectLayout(sheet, true);
            List<SourceRow> rows = new ArrayList<>();
            int last = sheet.getLastRowNum();
            if (last - layout.headerRowIndex() > MAX_ROWS) {
                throw new ApiException(400, "Export Pack Log has too many rows");
            }
            for (int r = layout.headerRowIndex() + 1; r <= last; r++) {
                Row row = sheet.getRow(r);
                if (row == null || isEmpty(row)) {
                    continue;
                }
                Map<String, String> cells = new LinkedHashMap<>();
                for (int c = 0; c < layout.headers().size(); c++) {
                    String header = layout.headers().get(c);
                    if (header == null || header.isBlank()) {
                        continue;
                    }
                    cells.put(header, cellString(row.getCell(c)));
                }
                String pack = cellString(row.getCell(layout.packLogCol()));
                String sku = cellString(row.getCell(layout.skuCol()));
                rows.add(new SourceRow(r + 1, blankToNull(pack), blankToNull(sku), cells));
            }
            return new ParsedSource(sheet.getSheetName(), layout, rows);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(400, "Could not read Export Pack Log workbook");
        }
    }

    public ParsedTemplate parseTemplate(byte[] bytes) {
        try (Workbook workbook = open(bytes)) {
            Sheet sheet = firstSheet(workbook);
            ColumnLayout layout = detectLayout(sheet, false);
            return new ParsedTemplate(sheet.getSheetName(), layout, bytes);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(400, "Could not read Bulk Order Tag Loops template");
        }
    }

    public byte[] generateFromTemplate(
            byte[] templateBytes,
            ColumnLayout templateLayout,
            List<SourceRow> eligibleRows,
            List<String> tagLoops) {
        if (eligibleRows.size() != tagLoops.size()) {
            throw new ApiException(500, "Row and Tag Loop counts do not match");
        }
        try (Workbook workbook = open(templateBytes); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.getSheetAt(0);
            // Clear existing data rows under the header while keeping the header/formatting shell.
            int last = sheet.getLastRowNum();
            for (int r = last; r > templateLayout.headerRowIndex(); r--) {
                Row existing = sheet.getRow(r);
                if (existing != null) {
                    sheet.removeRow(existing);
                }
            }
            for (int i = 0; i < eligibleRows.size(); i++) {
                SourceRow source = eligibleRows.get(i);
                int excelRow = templateLayout.headerRowIndex() + 1 + i;
                Row row = sheet.getRow(excelRow);
                if (row == null) {
                    row = sheet.createRow(excelRow);
                }
                // Copy any matching header values from source into template columns by header compact name.
                Map<String, String> byCompact = new LinkedHashMap<>();
                source.cells().forEach((k, v) -> byCompact.put(TagLoopColumnMapper.compact(k), v));
                for (int c = 0; c < templateLayout.headers().size(); c++) {
                    String header = templateLayout.headers().get(c);
                    String compact = TagLoopColumnMapper.compact(header);
                    if (compact.isEmpty()) {
                        continue;
                    }
                    String value = byCompact.get(compact);
                    if (value != null) {
                        ensureCell(row, c).setCellValue(value);
                    }
                }
                ensureCell(row, templateLayout.packLogCol()).setCellValue(nullToEmpty(source.packLogId()));
                ensureCell(row, templateLayout.skuCol()).setCellValue(nullToEmpty(source.skuCode()));
                ensureCell(row, templateLayout.tagLoopCol()).setCellValue(tagLoops.get(i));
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(500, "Could not generate Tag Loop workbook");
        }
    }

    public List<Map<String, String>> readDataRows(byte[] bytes, ColumnLayout expected) {
        try (Workbook workbook = open(bytes)) {
            Sheet sheet = firstSheet(workbook);
            ColumnLayout layout = detectLayout(sheet, false);
            if (!layout.fingerprint().equals(expected.fingerprint())) {
                throw new ApiException(409, "Uploaded workbook headers do not match the job template");
            }
            List<Map<String, String>> rows = new ArrayList<>();
            for (int r = layout.headerRowIndex() + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null || isEmpty(row)) {
                    continue;
                }
                Map<String, String> cells = new LinkedHashMap<>();
                cells.put("packLogId", blankToNull(cellString(row.getCell(layout.packLogCol()))));
                cells.put("skuCode", blankToNull(cellString(row.getCell(layout.skuCol()))));
                cells.put("tagLoop", blankToNull(cellString(row.getCell(layout.tagLoopCol()))));
                rows.add(cells);
            }
            return rows;
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(400, "Could not read uploaded Tag Loop workbook");
        }
    }

    private Workbook open(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length == 0) {
            throw new ApiException(400, "Workbook is empty");
        }
        // Reject legacy .xls magic roughly by requiring zip/xlsx OOXML.
        if (bytes.length < 4 || bytes[0] != 'P' || bytes[1] != 'K') {
            throw new ApiException(400, "Only .xlsx workbooks are supported");
        }
        try {
            return WorkbookFactory.create(new ByteArrayInputStream(bytes));
        } catch (Exception ex) {
            // Fallback create XSSF explicitly
            return new XSSFWorkbook(new ByteArrayInputStream(bytes));
        }
    }

    private Sheet firstSheet(Workbook workbook) {
        if (workbook.getNumberOfSheets() < 1) {
            throw new ApiException(400, "Workbook has no sheets");
        }
        return workbook.getSheetAt(0);
    }

    private ColumnLayout detectLayout(Sheet sheet, boolean source) {
        for (int r = 0; r <= Math.min(sheet.getLastRowNum(), MAX_HEADER_SCAN_ROWS - 1); r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            List<String> headers = readHeaders(row);
            if (headers.stream().allMatch(h -> h == null || h.isBlank())) {
                continue;
            }
            try {
                return source
                        ? TagLoopColumnMapper.requireSourceLayout(headers, r)
                        : TagLoopColumnMapper.requireTemplateLayout(headers, r);
            } catch (ApiException ignored) {
                // try next row
            }
        }
        throw new ApiException(
                400,
                source
                        ? "Could not find Pack Log ID / SKU Code headers in Export Pack Log"
                        : "Could not find Pack Log ID / SKU Code / Tag Loop headers in template");
    }

    private List<String> readHeaders(Row row) {
        int last = Math.max(row.getLastCellNum(), 0);
        List<String> headers = new ArrayList<>(last);
        for (int c = 0; c < last; c++) {
            headers.add(cellString(row.getCell(c)));
        }
        // trim trailing blanks
        while (!headers.isEmpty() && (headers.getLast() == null || headers.getLast().isBlank())) {
            headers.removeLast();
        }
        return headers;
    }

    private boolean isEmpty(Row row) {
        short last = row.getLastCellNum();
        if (last < 0) {
            return true;
        }
        for (int c = 0; c < last; c++) {
            String v = cellString(row.getCell(c));
            if (v != null && !v.isBlank()) {
                return false;
            }
        }
        return true;
    }

    private Cell ensureCell(Row row, int col) {
        Cell cell = row.getCell(col);
        if (cell == null) {
            cell = row.createCell(col, CellType.STRING);
        }
        return cell;
    }

    private String cellString(Cell cell) {
        if (cell == null) {
            return "";
        }
        // Prefer exact integer text for Pack Log IDs stored as Excel numbers (avoids scientific notation, F-10).
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            type = cell.getCachedFormulaResultType();
        }
        if (type == CellType.NUMERIC) {
            double value = cell.getNumericCellValue();
            if (Double.isFinite(value) && value == Math.rint(value) && Math.abs(value) < 1e15) {
                return java.math.BigDecimal.valueOf(value).toBigInteger().toString();
            }
            if (Double.isFinite(value)) {
                return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
            }
        }
        // Keep identifiers as strings for JSON/JS safety; normalize Excel numeric displays (e.g. 123.0 → 123).
        String raw = FORMATTER.formatCellValue(cell).trim();
        if (raw.matches("^-?\\d+\\.0$")) {
            return raw.substring(0, raw.length() - 2);
        }
        if (raw.matches("^-?\\d+(\\.\\d+)?[eE][+-]?\\d+$")) {
            try {
                return new java.math.BigDecimal(raw).toPlainString();
            } catch (NumberFormatException ignored) {
                return raw;
            }
        }
        return raw;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
