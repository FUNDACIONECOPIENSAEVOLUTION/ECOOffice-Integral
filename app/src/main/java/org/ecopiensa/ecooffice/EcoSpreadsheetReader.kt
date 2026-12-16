package org.ecopiensa.ecooffice

import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun EcoSpreadsheetReader(uri: Uri, zoom: Float, ods: Boolean) {
    val resolver = LocalContext.current.contentResolver
    var book by remember(uri, ods) { mutableStateOf<SpreadsheetPreview.Book?>(null) }
    var error by remember(uri, ods) { mutableStateOf<String?>(null) }
    var sheetIndex by remember(uri, ods) { mutableStateOf(0) }
    var page by remember(uri, ods) { mutableStateOf(0) }
    var detail by remember(uri, ods) { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(uri, ods) {
        try {
            book = withContext(Dispatchers.IO) {
                val input = resolver.openInputStream(uri) ?: error("Archivo inaccesible")
                input.use { SpreadsheetPreview.read(it, ods) }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "No se pudo leer el libro"
        }
    }
    Text("EcoExcel · " + (if (ods) "ODS" else "XLSX"))
    Text("Solo lectura · Valores sin formato; las fórmulas no se recalculan.")
    val current = book
    if (error != null) {
        Text(error!!)
    } else if (current == null) {
        CircularProgressIndicator()
    } else {
        val sheet = current.sheets[sheetIndex]
        Text("Hoja ${sheetIndex + 1} de ${current.sheets.size}: ${sheet.name}")
        Row {
            TextButton(enabled = sheetIndex > 0, onClick = { sheetIndex--; page = 0 }) { Text("Hoja anterior") }
            TextButton(enabled = sheetIndex + 1 < current.sheets.size, onClick = { sheetIndex++; page = 0 }) { Text("Hoja siguiente") }
        }
        if (current.truncated || sheet.truncated) {
            Text("Vista parcial: máximo 16 hojas, 200 filas, 40 columnas y 2.000 caracteres por celda; presupuesto total limitado.")
        }
        detail?.let { (address, value) ->
            AlertDialog(onDismissRequest = { detail = null }, title = { Text("Celda $address") },
                text = { Column(Modifier.heightIn(max = 350.dp).verticalScroll(rememberScrollState())) {
                    SelectionContainer { Text(value.ifEmpty { "Celda vacía" }) }
                } },
                confirmButton = { TextButton(onClick = { detail = null }) { Text("Cerrar") } })
        }
        val pageSize = 20
        val pages = ((sheet.rows.size + pageSize - 1) / pageSize).coerceAtLeast(1)
        val start = page * pageSize
        val end = minOf(start + pageSize, sheet.rows.size)
        if (sheet.rows.isEmpty()) Text("Hoja sin valores visibles")
        else {
            Text("Filas ${start + 1}–$end de ${sheet.rows.size}")
            Row {
                TextButton(enabled = page > 0, onClick = { page-- }) { Text("Filas anteriores") }
                TextButton(enabled = page + 1 < pages, onClick = { page++ }) { Text("Filas siguientes") }
            }
            val scroll = rememberScrollState()
            LaunchedEffect(sheetIndex) { scroll.scrollTo(0) }
            val cellWidth = 120.dp * zoom
            val outline = MaterialTheme.colorScheme.outline
            SelectionContainer {
                Column(Modifier.horizontalScroll(scroll)) {
                    Row {
                        Text("#", Modifier.width(44.dp).padding(4.dp))
                        repeat(sheet.columns) { column ->
                            val title = if (column < 26) ('A' + column).toString() else "A" + ('A' + (column - 26))
                            Text(title, Modifier.width(cellWidth).padding(4.dp))
                        }
                    }
                    for (row in start until end) {
                        Row {
                            Text((row + 1).toString(), Modifier.width(44.dp).padding(4.dp))
                            repeat(sheet.columns) { column ->
                                val value = sheet.rows[row].getOrElse(column) { "" }
                                val letter = if (column < 26) ('A' + column).toString() else "A" + ('A' + (column - 26))
                                Text(value,
                                    Modifier.width(cellWidth).border(0.5.dp, outline)
                                        .clickable(onClickLabel = "Ver celda $letter${row + 1}") { detail = "$letter${row + 1}" to value }
                                        .padding(4.dp),
                                    fontSize = (14f * zoom).sp, maxLines = 5)
                            }
                        }
                    }
                }
            }
        }
    }
}
