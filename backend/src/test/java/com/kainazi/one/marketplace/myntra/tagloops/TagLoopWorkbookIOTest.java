package com.kainazi.one.marketplace.myntra.tagloops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.kainazi.one.marketplace.myntra.tagloops.TagLoopWorkbookIO.ParsedSource;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopWorkbookIO.ParsedTemplate;
import com.kainazi.one.marketplace.myntra.tagloops.TagLoopWorkbookIO.SourceRow;
import com.kainazi.one.web.ApiException;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class TagLoopWorkbookIOTest {

    private final TagLoopWorkbookIO io = new TagLoopWorkbookIO();

    @Test
    void parsesSourceAndGeneratesFromTemplate() throws Exception {
        byte[] source = workbook(List.of("Pack Log ID", "SKU Code", "Extra"), List.of(
                List.of("PL-1", "SKU-A", "x"),
                List.of("PL-2", "SKU-B", "y")));
        byte[] template = workbook(List.of("Pack Log ID", "SKU Code", "Tag Loop"), List.of());

        ParsedSource parsed = io.parseSource(source);
        assertThat(parsed.rows()).hasSize(2);
        assertThat(parsed.rows().getFirst().packLogId()).isEqualTo("PL-1");

        ParsedTemplate tpl = io.parseTemplate(template);
        byte[] generated = io.generateFromTemplate(
                tpl.originalBytes(),
                tpl.layout(),
                parsed.rows(),
                List.of("MP001", "MP002"));

        List<Map<String, String>> rows = io.readDataRows(generated, tpl.layout());
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).get("tagLoop")).isEqualTo("MP001");
        assertThat(rows.get(1).get("skuCode")).isEqualTo("SKU-B");
    }

    @Test
    void rejectsMissingRequiredHeaders() throws Exception {
        byte[] bad = workbook(List.of("Foo", "Bar"), List.of(List.of("1", "2")));
        assertThatThrownBy(() -> io.parseSource(bad)).isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsLegacyXlsMagic() {
        assertThatThrownBy(() -> io.parseSource(new byte[] {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0}))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void keepsLargeNumericPackLogIdsAsPlainIntegers() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Pack Log ID");
            header.createCell(1).setCellValue("SKU Code");
            Row data = sheet.createRow(1);
            data.createCell(0).setCellValue(9_007_199_254_740_991d); // 15 significant digits
            data.createCell(1).setCellValue("SKU-A");
            wb.write(out);
            ParsedSource parsed = io.parseSource(out.toByteArray());
            assertThat(parsed.rows()).hasSize(1);
            assertThat(parsed.rows().getFirst().packLogId()).doesNotContainIgnoringCase("e");
            assertThat(parsed.rows().getFirst().packLogId()).matches("^\\d+$");
        }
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
}
