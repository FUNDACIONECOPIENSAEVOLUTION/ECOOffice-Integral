package org.ecopiensa.ecooffice;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Real ZIP/XML fixtures also runnable on an ordinary JVM without Android or JUnit. */
final class SpreadsheetPreviewFixtures {
    private static final String X = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PR = "http://schemas.openxmlformats.org/package/2006/relationships";
    private static final String O = "urn:oasis:names:tc:opendocument:xmlns:office:1.0";
    private static final String T = "urn:oasis:names:tc:opendocument:xmlns:table:1.0";
    private static final String TX = "urn:oasis:names:tc:opendocument:xmlns:text:1.0";
    private static byte[] zip(Map<String,String> entries) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream output = new ZipOutputStream(bytes)) {
            for (Map.Entry<String,String> e : entries.entrySet()) {
                output.putNextEntry(new ZipEntry(e.getKey()));
                output.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                output.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
    private static void equal(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
    private static void check(boolean value) { if (!value) throw new AssertionError("Condition failed"); }
    private static Map<String,String> xlsx(String first, String second) {
        Map<String,String> parts = new LinkedHashMap<>();
        // Workbook relationship order is intentionally different from ZIP and numeric filenames.
        parts.put("xl/worksheets/sheet1.xml", "<worksheet xmlns='"+X+"'><sheetData>"+second+"</sheetData></worksheet>");
        parts.put("xl/workbook.xml", "<workbook xmlns='"+X+"' xmlns:r='"+R+"'><sheets><sheet name='Ventas' r:id='b'/><sheet name='Inventario' r:id='a'/></sheets></workbook>");
        parts.put("xl/_rels/workbook.xml.rels", "<Relationships xmlns='"+PR+"'><Relationship Id='a' Type='"+R+"/worksheet' Target='worksheets/sheet1.xml'/><Relationship Id='b' Type='"+R+"/worksheet' Target='/xl/worksheets/sheet2.xml'/></Relationships>");
        parts.put("xl/sharedStrings.xml", "<sst xmlns='"+X+"'><si><r><t>Eco</t></r><r><t>piensa</t></r><rPh><t>ignored</t></rPh></si></sst>");
        parts.put("xl/worksheets/sheet2.xml", "<worksheet xmlns='"+X+"'><sheetData>"+first+"</sheetData></worksheet>");
        return parts;
    }
    private static SpreadsheetPreview.Book read(Map<String,String> parts, boolean ods) throws Exception {
        return SpreadsheetPreview.read(new ByteArrayInputStream(zip(parts)), ods);
    }
    static void xlsxValuesAndOrder() throws Exception {
        SpreadsheetPreview.Book book = read(xlsx(
            "<row r='2'><c r='B2' t='s'><v>0</v></c><c r='D2' t='inlineStr'><is><r><t>Ár</t></r><r><t>bol</t></r></is></c><c r='E2'><f>2+3</f><v>5</v></c><c r='F2'><f>2+4</f></c><c r='G2' t='b'><v>1</v></c></row>",
            "<row><c><v>23.5</v></c></row>"), false);
        equal(2, book.sheets.size());
        SpreadsheetPreview.Sheet s = book.sheets.get(0);
        equal("Ventas", s.name);
        equal(0, s.rows.get(0).size());
        equal("", s.rows.get(1).get(0));
        equal("Ecopiensa", s.rows.get(1).get(1));
        equal("Árbol", s.rows.get(1).get(3));
        equal("5 [fórmula]", s.rows.get(1).get(4));
        equal("=2+4", s.rows.get(1).get(5));
        equal("TRUE", s.rows.get(1).get(6));
        equal(7, s.columns);
        equal("Inventario", book.sheets.get(1).name);
        equal("23.5", book.sheets.get(1).rows.get(0).get(0));
        check(!s.truncated && !book.truncated);
    }
    private static String odsContent(String tables) {
        return "<office:document-content xmlns:office='"+O+"' xmlns:table='"+T+"' xmlns:text='"+TX+"'><office:body><office:spreadsheet>"+tables+"</office:spreadsheet></office:body></office:document-content>";
    }
    static void odsValuesAndRepetitions() throws Exception {
        String tables = "<table:table table:name='Costos'><table:table-header-rows><table:table-row><table:table-cell table:number-columns-repeated='2'/><table:table-cell><text:p>Hola<text:s text:c='2'/>mundo<text:tab/>!</text:p></table:table-cell></table:table-row></table:table-header-rows>"
            +"<table:table-row-group><table:table-row table:number-rows-repeated='2'><table:table-cell table:number-columns-repeated='2' office:value='7'/><table:table-cell table:formula='of:=SUM([.A2:.B2])' office:value='14'/></table:table-row></table:table-row-group>"
            +"<table:table-row table:number-rows-repeated='1000000'><table:table-cell table:number-columns-repeated='1000000'/></table:table-row></table:table>"
            +"<table:table table:name='Vacía'/>";
        SpreadsheetPreview.Book book = read(Map.of("content.xml", odsContent(tables)), true);
        SpreadsheetPreview.Sheet s = book.sheets.get(0);
        equal("Costos", s.name);
        equal(3, s.rows.size());
        equal("Hola  mundo\t!", s.rows.get(0).get(2));
        equal("7", s.rows.get(1).get(1));
        equal("14 [fórmula]", s.rows.get(2).get(2));
        check(!s.truncated);
        equal(0, book.sheets.get(1).rows.size());
    }
    static void boundedPreviews() throws Exception {
        SpreadsheetPreview.Sheet s = read(xlsx("<row r='200'><c r='AN200'><v>9</v></c><c r='AO200'><v>10</v></c></row><row r='201'><c r='A201'><v>11</v></c></row>", ""), false).sheets.get(0);
        equal(200, s.rows.size()); equal(40, s.columns); equal("9", s.rows.get(199).get(39)); check(s.truncated);
        String longValue = "x".repeat(3000);
        String tables = "<table:table table:name='Grande'><table:table-row table:number-rows-repeated='1000000'><table:table-cell table:number-columns-repeated='1000000'><text:p>"+longValue+"</text:p></table:table-cell></table:table-row></table:table>";
        SpreadsheetPreview.Sheet ods = read(Map.of("content.xml", odsContent(tables)), true).sheets.get(0);
        equal(200, ods.rows.size()); equal(40, ods.columns); equal(2000, ods.rows.get(0).get(0).length()); check(ods.truncated);
        long chars = 0;
        for (java.util.List<String> row : ods.rows) for (String value : row) chars += value.length();
        check(chars <= 1000000);
    }
    static void rejectsUnsafeAndMalformed() throws Exception {
        Map<String,String> parts = xlsx("", "");
        parts.put("xl/workbook.xml", "<!DOCTYPE workbook [<!ENTITY x SYSTEM 'file:///etc/passwd'>]><workbook xmlns='"+X+"'>&x;</workbook>");
        expectFailure(parts, false);
        Map<String,String> malformed = xlsx("<row r='1'><c r='A2'><v>7</v></c></row>", "");
        expectFailure(malformed, false);
        Map<String,String> invalidShared = xlsx("<row r='1'><c r='A1' t='s'><v>8</v></c></row>", "");
        expectFailure(invalidShared, false);
        Map<String,String> path = xlsx("", "");
        path.put("xl/_rels/workbook.xml.rels", "<Relationships xmlns='"+PR+"'><Relationship Id='b' Type='"+R+"/worksheet' Target='../secret.xml'/></Relationships>");
        expectFailure(path, false);
        expectFailure(Map.of("content.xml", odsContent("<table:table><table:table-row table:number-rows-repeated='0'/></table:table>")), true);
    }
    private static void expectFailure(Map<String,String> parts, boolean ods) throws Exception {
        try { read(parts, ods); } catch (Exception expected) { return; }
        throw new AssertionError("Unsafe or malformed file was accepted");
    }
    public static void main(String[] args) throws Exception {
        xlsxValuesAndOrder(); System.out.println("PASS XLSX relationships, sparse cells, shared/inline text, formula and boolean");
        odsValuesAndRepetitions(); System.out.println("PASS ODS rows, repeats, whitespace, cached formula and empty sheet");
        boundedPreviews(); System.out.println("PASS bounds and text budget");
        rejectsUnsafeAndMalformed(); System.out.println("PASS rejects unsafe XML, references, repetition and paths");
    }
}
