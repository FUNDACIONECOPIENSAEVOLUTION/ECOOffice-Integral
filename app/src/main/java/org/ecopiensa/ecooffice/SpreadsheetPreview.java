package org.ecopiensa.ecooffice;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/** Local, read-only spreadsheet fallback. Never evaluates formulas or external links. */
public final class SpreadsheetPreview {
    public static final int MAX_ROWS = 200, MAX_COLUMNS = 40, MAX_SHEETS = 16;
    private static final int MAX_CELL_CHARS = 2000, MAX_PART = 8 * 1024 * 1024;
    private static final String X = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PR = "http://schemas.openxmlformats.org/package/2006/relationships";
    private static final String O = "urn:oasis:names:tc:opendocument:xmlns:office:1.0";
    private static final String T = "urn:oasis:names:tc:opendocument:xmlns:table:1.0";
    private static final String TX = "urn:oasis:names:tc:opendocument:xmlns:text:1.0";

    public static final class Book {
        public final List<Sheet> sheets;
        public final boolean truncated;
        Book(List<Sheet> sheets, boolean truncated) {
            this.sheets = Collections.unmodifiableList(sheets);
            this.truncated = truncated;
        }
    }

    public static final class Sheet {
        public final String name;
        public final List<List<String>> rows;
        public final int columns;
        public final boolean truncated;
        Sheet(String name, List<List<String>> rows, int columns, boolean truncated) {
            this.name = name;
            List<List<String>> copies = new ArrayList<>();
            for (List<String> row : rows) copies.add(Collections.unmodifiableList(row));
            this.rows = Collections.unmodifiableList(copies);
            this.columns = columns;
            this.truncated = truncated;
        }
    }

    private static final class Budget { int remaining = 1000000; }
    private static final class Grid {
        final String name;
        final Budget budget;
        final List<List<String>> rows = new ArrayList<>();
        int columns;
        boolean truncated;
        Grid(String name, Budget budget) { this.name = name.substring(0, Math.min(name.length(), 128)); this.budget = budget; if (name.length() > 128) truncated = true; }
        void put(long row, long col, String value) throws IOException {
            if (row >= MAX_ROWS || col >= MAX_COLUMNS) {
                if (!value.isEmpty()) truncated = true;
                return;
            }
            if (row < 0 || col < 0) throw new IOException("Coordenada de celda inválida");
            int allowed = Math.min(MAX_CELL_CHARS, budget.remaining);
            if (value.length() > allowed) {
                value = value.substring(0, allowed);
                truncated = true;
            }
            budget.remaining -= value.length();
            while (rows.size() <= row) rows.add(new ArrayList<>());
            List<String> line = rows.get((int) row);
            while (line.size() <= col) line.add("");
            line.set((int) col, value);
            columns = Math.max(columns, (int) col + 1);
        }
        Sheet finish() { return new Sheet(name, rows, columns, truncated); }
    }

    public static Book read(InputStream source, boolean ods) throws Exception {
        Map<String, byte[]> parts = readParts(source, ods);
        return ods ? readOds(parts) : readXlsx(parts);
    }

    private static Map<String, byte[]> readParts(InputStream source, boolean ods) throws IOException {
        Map<String, byte[]> parts = new LinkedHashMap<>();
        java.util.Set<String> names = new java.util.HashSet<>();
        long total = 0, retained = 0;
        try (ZipInputStream zip = new ZipInputStream(source)) {
            byte[] buffer = new byte[8192];
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                String name = entry.getName();
                if (names.size() >= 4096 || !names.add(name)) throw new IOException("ZIP con demasiadas entradas o duplicadas");
                boolean wanted = ods ? name.equals("content.xml") :
                    name.equals("xl/workbook.xml") || name.equals("xl/_rels/workbook.xml.rels") ||
                    name.equals("xl/sharedStrings.xml") || (name.startsWith("xl/worksheets/") && name.endsWith(".xml"));
                ByteArrayOutputStream out = wanted ? new ByteArrayOutputStream() : null;
                for (int n; (n = zip.read(buffer)) != -1; ) {
                    total += n;
                    if (total > 64L * 1024 * 1024) throw new IOException("Libro demasiado grande");
                    if (out != null) {
                        retained += n;
                        if ((long) out.size() + n > MAX_PART || retained > 24L * 1024 * 1024)
                            throw new IOException("Contenido de hoja demasiado grande");
                        out.write(buffer, 0, n);
                    }
                }
                if (out != null) parts.put(name, out.toByteArray());
            }
        }
        return parts;
    }

    // OOXML and ODF need no DTD. Reject declarations before parsing (also UTF-16/32);
    // prevent resolving external entities even on Android DOM implementations with limited features.
    private static Element xml(Map<String, byte[]> parts, String name) throws Exception {
        byte[] bytes = parts.get(name);
        if (bytes == null) throw new IOException("Falta una parte del libro: " + name);
        String ascii = new String(bytes, StandardCharsets.ISO_8859_1).replace(String.valueOf((char) 0), "").toUpperCase(java.util.Locale.ROOT);
        if (ascii.contains("<!DOCTYPE") || ascii.contains("<!ENTITY")) throw new IOException("DTD y entidades no permitidas");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        for (String feature : new String[] {
                "http://xml.org/sax/features/external-general-entities",
                "http://xml.org/sax/features/external-parameter-entities",
                "http://apache.org/xml/features/disallow-doctype-decl"}) {
            try { factory.setFeature(feature, feature.endsWith("disallow-doctype-decl")); }
            catch (javax.xml.parsers.ParserConfigurationException ignored) { /* already rejected */ }
        }
        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setEntityResolver((publicId, systemId) -> { throw new SAXException("Resolución externa prohibida"); });
        Document doc = builder.parse(new java.io.ByteArrayInputStream(bytes));
        if (doc.getDoctype() != null) throw new IOException("DTD no permitido");
        return doc.getDocumentElement();
    }

    private static boolean is(Element element, String ns, String local) {
        return ns.equals(element.getNamespaceURI()) && local.equals(element.getLocalName());
    }
    private static List<Element> children(Element root) {
        List<Element> result = new ArrayList<>();
        for (Node n = root.getFirstChild(); n != null; n = n.getNextSibling())
            if (n instanceof Element) result.add((Element) n);
        return result;
    }
    private static List<Element> children(Element root, String ns, String name) {
        List<Element> result = new ArrayList<>();
        for (Element e : children(root)) if (is(e, ns, name)) result.add(e);
        return result;
    }
    private static Element child(Element root, String ns, String name) {
        for (Element e : children(root)) if (is(e, ns, name)) return e;
        return null;
    }
    private static String string(Element root, String ns, String name) {
        Element e = child(root, ns, name);
        return e == null ? "" : e.getTextContent();
    }
    private static String richXlsx(Element root) {
        if (root == null) return "";
        StringBuilder result = new StringBuilder();
        for (Element e : children(root)) {
            if (is(e, X, "t")) result.append(e.getTextContent());
            else if (is(e, X, "r")) result.append(string(e, X, "t"));
        }
        return result.toString();
    }
    private static String worksheetPath(String target) throws IOException {
        String path = target.startsWith("/") ? target.substring(1) : "xl/" + target;
        if (!path.matches("xl/worksheets/[A-Za-z0-9_.-]+\\.xml") || path.contains(".."))
            throw new IOException("Ruta de hoja no compatible");
        return path;
    }
    private static Book readXlsx(Map<String, byte[]> parts) throws Exception {
        Element workbook = xml(parts, "xl/workbook.xml");
        Element rels = xml(parts, "xl/_rels/workbook.xml.rels");
        if (!is(workbook, X, "workbook") || !is(rels, PR, "Relationships")) throw new IOException("XLSX inválido");
        Map<String, String> targets = new LinkedHashMap<>();
        for (Element rel : children(rels, PR, "Relationship")) {
            if (!(R + "/worksheet").equals(rel.getAttribute("Type")) || "External".equalsIgnoreCase(rel.getAttribute("TargetMode"))) continue;
            String id = rel.getAttribute("Id");
            if (id.isEmpty() || targets.put(id, rel.getAttribute("Target")) != null) throw new IOException("Relación de hoja inválida");
        }
        List<String> shared = new ArrayList<>();
        if (parts.containsKey("xl/sharedStrings.xml")) {
            Element strings = xml(parts, "xl/sharedStrings.xml");
            if (!is(strings, X, "sst")) throw new IOException("Tabla de cadenas inválida");
            for (Element si : children(strings, X, "si")) {
                if (shared.size() >= 200000) throw new IOException("Demasiadas cadenas compartidas");
                shared.add(richXlsx(si));
            }
        }
        Element sheetList = child(workbook, X, "sheets");
        if (sheetList == null) throw new IOException("Libro sin hojas");
        List<Sheet> sheets = new ArrayList<>();
        Budget budget = new Budget();
        boolean truncated = false;
        for (Element sheet : children(sheetList, X, "sheet")) {
            if (sheets.size() >= MAX_SHEETS) { truncated = true; break; }
            String path = targets.get(sheet.getAttributeNS(R, "id"));
            if (path == null) { truncated = true; continue; } // chartsheets and external links are not rendered
            Element worksheet = xml(parts, worksheetPath(path));
            if (!is(worksheet, X, "worksheet")) throw new IOException("Hoja XLSX inválida");
            Grid grid = new Grid(sheet.getAttribute("name"), budget);
            Element data = child(worksheet, X, "sheetData");
            long previousRow = 0;
            if (data != null) for (Element row : children(data, X, "row")) {
                long rowNumber = positive(row.getAttribute("r"), previousRow + 1);
                if (rowNumber <= previousRow || rowNumber > 1048576) throw new IOException("Fila XLSX inválida");
                previousRow = rowNumber;
                long nextColumn = 0;
                for (Element cell : children(row, X, "c")) {
                    String ref = cell.getAttribute("r");
                    long column = nextColumn;
                    if (!ref.isEmpty()) {
                        int offset = 0; column = 0;
                        while (offset < ref.length() && ref.charAt(offset) >= 'A' && ref.charAt(offset) <= 'Z') {
                            if (offset >= 3) throw new IOException("Columna XLSX inválida");
                            column = column * 26 + ref.charAt(offset++) - 'A' + 1;
                        }
                        if (offset == 0 || offset == ref.length() || positive(ref.substring(offset), -1) != rowNumber)
                            throw new IOException("Referencia de celda inválida");
                        column--;
                    }
                    if (column < nextColumn || column >= 16384) throw new IOException("Columna XLSX inválida");
                    nextColumn = column + 1;
                    String type = cell.getAttribute("t"), value = string(cell, X, "v");
                    if ("s".equals(type)) {
                        int i = Integer.parseInt(value);
                        if (i < 0 || i >= shared.size()) throw new IOException("Cadena compartida inválida");
                        value = shared.get(i);
                    } else if ("inlineStr".equals(type)) value = richXlsx(child(cell, X, "is"));
                    else if ("b".equals(type)) value = "1".equals(value) ? "TRUE" : "0".equals(value) ? "FALSE" : value;
                    Element formula = child(cell, X, "f");
                    if (formula != null) {
                        String f = formula.getTextContent();
                        value = value.isEmpty() ? ("=" + (f.isEmpty() ? "[fórmula]" : f)) : value + " [fórmula]";
                    }
                    grid.put(rowNumber - 1, column, value);
                }
            }
            sheets.add(grid.finish());
        }
        if (sheets.isEmpty()) throw new IOException("No se encontraron hojas compatibles");
        return new Book(sheets, truncated);
    }

    private static long positive(String s, long fallback) throws IOException {
        if (s.isEmpty()) return fallback;
        try {
            long n = Long.parseLong(s);
            if (n <= 0 || n > Integer.MAX_VALUE) throw new NumberFormatException();
            return n;
        } catch (NumberFormatException ex) { throw new IOException("Índice o repetición inválidos"); }
    }

    private static String odfText(Element root, int depth) throws IOException {
        if (depth > 40) throw new IOException("Texto ODS demasiado profundo");
        StringBuilder result = new StringBuilder();
        for (Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n.getNodeType() == Node.TEXT_NODE || n.getNodeType() == Node.CDATA_SECTION_NODE) result.append(n.getNodeValue());
            else if (n instanceof Element) {
                Element e = (Element) n;
                if (is(e, TX, "s")) {
                    int count = (int) Math.min(MAX_CELL_CHARS + 1L, positive(e.getAttributeNS(TX, "c"), 1));
                    for (int i = 0; i < count; i++) result.append(' ');
                } else if (is(e, TX, "tab")) result.append('\t');
                else if (is(e, TX, "line-break")) result.append('\n');
                else if (TX.equals(e.getNamespaceURI())) result.append(odfText(e, depth + 1));
            }
            if (result.length() > MAX_CELL_CHARS) return result.substring(0, MAX_CELL_CHARS + 1);
        }
        return result.toString();
    }

    private static String odfCell(Element e) throws IOException {
        StringBuilder text = new StringBuilder();
        for (Element p : children(e, TX, "p")) {
            if (text.length() > 0) text.append('\n');
            text.append(odfText(p, 0));
            if (text.length() > MAX_CELL_CHARS) break;
        }
        String value = text.toString();
        if (value.isEmpty()) {
            for (String attr : new String[] {"string-value", "value", "date-value", "time-value", "boolean-value"}) {
                value = e.getAttributeNS(O, attr);
                if (!value.isEmpty()) break;
            }
        }
        String formula = e.getAttributeNS(T, "formula");
        if (!formula.isEmpty()) value = value.isEmpty() ? formula : value + " [fórmula]";
        return value;
    }

    private static void odfRows(Element node, Grid grid, long[] rowIndex, int depth) throws IOException {
        if (depth > 30) throw new IOException("Agrupación ODS demasiado profunda");
        for (Element row : children(node)) {
            if (is(row, T, "table-row-group") || is(row, T, "table-header-rows") || is(row, T, "table-rows")) {
                odfRows(row, grid, rowIndex, depth + 1);
            } else if (is(row, T, "table-row")) {
                long repeat = positive(row.getAttributeNS(T, "number-rows-repeated"), 1);
                long col = 0;
                for (Element cell : children(row)) {
                    if (!is(cell, T, "table-cell") && !is(cell, T, "covered-table-cell")) continue;
                    long cols = positive(cell.getAttributeNS(T, "number-columns-repeated"), 1);
                    String value = is(cell, T, "covered-table-cell") ? "" : odfCell(cell);
                    if (!value.isEmpty()) {
                        if (rowIndex[0] + repeat > MAX_ROWS || col + cols > MAX_COLUMNS) grid.truncated = true;
                        for (long r = rowIndex[0]; r < Math.min(rowIndex[0] + repeat, MAX_ROWS); r++)
                            for (long c = col; c < Math.min(col + cols, MAX_COLUMNS); c++) grid.put(r, c, value);
                    }
                    col = Math.min((long) MAX_COLUMNS, col + cols);
                }
                rowIndex[0] = Math.min((long) MAX_ROWS, rowIndex[0] + repeat);
            }
        }
    }
    private static Book readOds(Map<String, byte[]> parts) throws Exception {
        Element root = xml(parts, "content.xml");
        Element body = child(root, O, "body");
        Element spreadsheet = body == null ? null : child(body, O, "spreadsheet");
        if (spreadsheet == null) throw new IOException("ODS inválido");
        List<Sheet> sheets = new ArrayList<>();
        Budget budget = new Budget();
        boolean truncated = false;
        for (Element table : children(spreadsheet, T, "table")) {
            if (sheets.size() >= MAX_SHEETS) { truncated = true; break; }
            Grid grid = new Grid(table.getAttributeNS(T, "name"), budget);
            odfRows(table, grid, new long[] {0}, 0);
            sheets.add(grid.finish());
        }
        if (sheets.isEmpty()) throw new IOException("No se encontraron hojas");
        return new Book(sheets, truncated);
    }
}
