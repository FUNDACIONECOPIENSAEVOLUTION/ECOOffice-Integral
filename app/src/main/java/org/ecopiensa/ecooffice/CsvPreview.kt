package org.ecopiensa.ecooffice

import java.io.Reader

internal data class CsvPreview(val rows: List<List<String>>, val truncated: Boolean)

// Bounded RFC 4180-style reader; supports quoted separators, CRLF and multiline cells.
internal fun readCsvPreview(input: Reader, separator: Char = ',', maxRows: Int = 200,
                            maxColumns: Int = 50, maxChars: Int = 500000): CsvPreview {
    require(maxRows > 0 && maxColumns > 0 && maxChars > 0)
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var quoted = false
    var closed = false
    var skipLf = false
    var count = 0
    var active = false
    fun field() {
        require(row.size < maxColumns) { "Demasiadas columnas para la vista previa" }
        row.add(cell.toString())
        cell.clear()
        closed = false
    }
    fun record() { field(); rows.add(row); row = mutableListOf(); active = false }
    while (true) {
        val code = input.read()
        if (code == -1) break
        if (++count > maxChars) return CsvPreview(rows, true)
        val c = code.toChar()
        if (count == 1 && c == '\uFEFF') continue
        if (skipLf) { skipLf = false; if (c == '\n') continue }
        if (rows.size >= maxRows) return CsvPreview(rows, true)
        active = true
        if (quoted) {
            if (c == '"') { quoted = false; closed = true } else cell.append(c)
        } else if (closed && c == '"') {
            cell.append('"'); quoted = true; closed = false
        } else if (c == separator) field()
        else if (c == '\r' || c == '\n') { record(); skipLf = c == '\r' }
        else {
            require(!closed) { "CSV: carácter después de comillas de cierre" }
            if (c == '"' && cell.isEmpty()) quoted = true
            else { require(c != '"') { "CSV: comillas inesperadas" }; cell.append(c) }
        }
    }
    require(!quoted) { "CSV: campo entre comillas incompleto" }
    if (active || row.isNotEmpty()) record()
    return CsvPreview(rows, false)
}
