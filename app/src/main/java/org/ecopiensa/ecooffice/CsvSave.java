package org.ecopiensa.ecooffice;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Bounded UTF-8 CSV copy export; no evaluation or implicit modification of cell values. */
public final class CsvSave {
    public static final int MAX_ROWS = 200, MAX_COLUMNS = 50, MAX_CHARS = 500000;
    private CsvSave() {}

    public static byte[] encode(List<? extends List<String>> rows, char separator) {
        if (separator != ',' && separator != ';') throw new IllegalArgumentException("Separador no admitido");
        if (rows.size() > MAX_ROWS) throw new IllegalArgumentException("Máximo 200 filas");
        StringBuilder out = new StringBuilder();
        for (List<String> row : rows) {
            if (row.isEmpty() || row.size() > MAX_COLUMNS) throw new IllegalArgumentException("Fila inválida o demasiadas columnas");
            for (int i = 0; i < row.size(); i++) {
                if (i > 0) out.append(separator);
                String cell = row.get(i);
                if (cell == null || cell.indexOf(0) >= 0) throw new IllegalArgumentException("Celda inválida");
                // Validate before appending: avoid generating oversized copies.
                if (cell.length() > MAX_CHARS || out.length() + cell.length() > MAX_CHARS)
                    throw new IllegalArgumentException("CSV supera 500.000 caracteres");
                boolean quote = cell.isEmpty() || cell.indexOf(separator) >= 0 ||
                    cell.indexOf('"') >= 0 || cell.indexOf('\n') >= 0 || cell.indexOf('\r') >= 0 ||
                    (i == 0 && cell.startsWith("\uFEFF"));
                if (quote) out.append('"');
                for (int j = 0; j < cell.length(); j++) {
                    char c = cell.charAt(j);
                    if (c == '"') out.append('"');
                    out.append(c);
                    if (out.length() > MAX_CHARS) throw new IllegalArgumentException("CSV supera 500.000 caracteres");
                }
                if (quote) out.append('"');
            }
            out.append("\r\n");
            if (out.length() > MAX_CHARS) throw new IllegalArgumentException("CSV supera 500.000 caracteres");
        }
        try {
            java.nio.ByteBuffer buffer = StandardCharsets.UTF_8.newEncoder().encode(java.nio.CharBuffer.wrap(out));
            byte[] result = new byte[buffer.remaining()];
            buffer.get(result);
            return result;
        } catch (java.nio.charset.CharacterCodingException e) {
            throw new IllegalArgumentException("Texto Unicode inválido");
        }
    }
}
