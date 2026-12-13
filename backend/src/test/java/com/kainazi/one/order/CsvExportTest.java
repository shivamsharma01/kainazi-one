package com.kainazi.one.order;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CsvExportTest {

    @Test
    void prefixesFormulaLeadingValues() {
        assertThat(CsvExport.escape("=1+1")).isEqualTo("'=1+1");
        assertThat(CsvExport.escape("=HYPERLINK(\"http://evil\")"))
                .isEqualTo("\"'=HYPERLINK(\"\"http://evil\"\")\"");
        assertThat(CsvExport.escape("+cmd")).isEqualTo("'+cmd");
        assertThat(CsvExport.escape("-2+3")).isEqualTo("'-2+3");
        assertThat(CsvExport.escape("@SUM(A1)")).isEqualTo("'@SUM(A1)");
        assertThat(CsvExport.escape("\t=cmd")).isEqualTo("'\t=cmd");
        assertThat(CsvExport.escape("\r=cmd")).isEqualTo("\"'\r=cmd\"");
    }

    @Test
    void prefixesLeadingWhitespaceThenFormula() {
        assertThat(CsvExport.escape("  =1+1")).isEqualTo("'  =1+1");
    }

    @Test
    void quotesCommasAndEscapesQuotes() {
        assertThat(CsvExport.escape("a,b")).isEqualTo("\"a,b\"");
        assertThat(CsvExport.escape("say \"hi\"")).isEqualTo("\"say \"\"hi\"\"\"");
    }

    @Test
    void quotesNewlinesAndCarriageReturns() {
        assertThat(CsvExport.escape("line1\nline2")).isEqualTo("\"line1\nline2\"");
        assertThat(CsvExport.escape("a\rb")).isEqualTo("\"a\rb\"");
    }

    @Test
    void preservesNormalAndUnicodeIdentifiers() {
        assertThat(CsvExport.escape("ORD-12345")).isEqualTo("ORD-12345");
        assertThat(CsvExport.escape("注文-42")).isEqualTo("注文-42");
    }

    @Test
    void nullBecomesEmpty() {
        assertThat(CsvExport.escape(null)).isEqualTo("");
    }
}
