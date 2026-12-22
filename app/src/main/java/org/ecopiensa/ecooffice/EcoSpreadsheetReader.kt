package org.ecopiensa.ecooffice

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class SheetCell(val sheet: String, val row: Int, val column: Int) {
    val address: String get() = (if (column < 26) ('A' + column).toString() else "A" + ('A' + (column - 26))) + (row + 1)
}

private fun snapshotSpreadsheet(resolver: ContentResolver, uri: Uri, file: File): String =
    (resolver.openInputStream(uri) ?: error("Archivo inaccesible")).use { input ->
        file.outputStream().use { XlsxEditor.snapshot(input, it) }
    }

@Composable
internal fun EcoSpreadsheetReader(uri: Uri, zoom: Float, ods: Boolean) {
    val format = if (ods) "ODS" else "XLSX"
    val extension = if (ods) ".ods" else ".xlsx"
    val mime = if (ods) "application/vnd.oasis.opendocument.spreadsheet"
        else "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    val context = LocalContext.current
    val resolver = context.contentResolver
    val scope = rememberCoroutineScope()
    var book by remember(uri, ods) { mutableStateOf<SpreadsheetPreview.Book?>(null) }
    var fingerprint by remember(uri, ods) { mutableStateOf<String?>(null) }
    var error by remember(uri, ods) { mutableStateOf<String?>(null) }
    var sheetIndex by remember(uri, ods) { mutableStateOf(0) }
    var page by remember(uri, ods) { mutableStateOf(0) }
    var detail by remember(uri, ods) { mutableStateOf<Pair<SheetCell, String>?>(null) }
    val edits = remember(uri, ods) { mutableStateMapOf<SheetCell, XlsxEditor.Edit>() }
    var editing by remember(uri, ods) { mutableStateOf(false) }
    var editText by remember(uri, ods) { mutableStateOf("") }
    var numeric by remember(uri, ods) { mutableStateOf(false) }
    var status by remember(uri, ods) { mutableStateOf("") }
    var busy by remember(uri, ods) { mutableStateOf(false) }
    var pending by remember(uri, ods) { mutableStateOf<List<XlsxEditor.Edit>?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { target ->
        val changes = pending
        val expected = fingerprint
        pending = null
        if (target != null && changes != null && expected != null) {
            if (target == uri) status = "Elija un destino distinto del original."
            else {
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            val source = File.createTempFile("eco-sheet-source-", extension, context.cacheDir)
                            var result: File? = null
                            try {
                                require(snapshotSpreadsheet(resolver, uri, source) == expected) { "El original cambió; vuelva a abrirlo antes de editar." }
                                val staged = File.createTempFile("eco-sheet-result-", extension, context.cacheDir)
                                result = staged
                                staged.outputStream().use {
                                    if (ods) OdsEditor.write(source, it, changes)
                                    else XlsxEditor.write(source, it, changes)
                                }
                                // Reopen the complete staged package before writing to the selected destination.
                                staged.inputStream().use { SpreadsheetPreview.read(it, ods) }
                                (resolver.openOutputStream(target, "wt") ?: error("Sin acceso al destino")).use { out ->
                                    staged.inputStream().use { it.copyTo(out) }
                                }
                            } finally { source.delete(); result?.delete() }
                        }
                        status = "Copia $format guardada. El original permanece intacto. Abra la copia para continuar; las fórmulas requieren recalcular."
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (e: Exception) { status = "No se guardó una copia válida: " + (e.message ?: "Error") + ". Revise el destino, que puede estar vacío o incompleto." }
                    finally { busy = false }
                }
            }
        }
    }
    LaunchedEffect(uri, ods) {
        try {
            val loaded = withContext(Dispatchers.IO) {
                val source = File.createTempFile("eco-sheet-preview-", extension, context.cacheDir)
                try {
                    val hash = snapshotSpreadsheet(resolver, uri, source)
                    Pair(source.inputStream().use { SpreadsheetPreview.read(it, ods) }, hash)
                } finally { source.delete() }
            }
            book = loaded.first
            fingerprint = loaded.second
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "No se pudo leer el libro"
        }
    }
    Text("EcoExcel · $format")
    Text("Vista de valores sin formato. Edición acotada de celdas $format existentes; fórmulas, celdas combinadas y texto enriquecido protegidos.")
    if (ods) Text("Las filas y celdas repetidas, así como las fórmulas matriciales, no se editan.")
    val current = book
    val locked = busy || pending != null
    if (error != null) {
        Text(error!!)
    } else if (current == null) {
        CircularProgressIndicator()
    } else {
        if (fingerprint != null) {
            if (!editing) OutlinedButton(enabled = !locked, onClick = { editing = true; status = "" }) { Text("Editar copia $format") }
            else {
                Text("Toque una celda para cambiar texto o número. No se crean celdas nuevas ni se recalculan fórmulas. Guarde antes de cerrar.")
                Text("Cambios pendientes: ${edits.size}/256")
                Button(enabled = !locked && edits.isNotEmpty(), onClick = {
                    pending = edits.values.toList()
                    try { save.launch("ECOOffice-editado$extension") }
                    catch (e: Exception) { pending = null; status = e.message ?: "No se pudo abrir el selector" }
                }) { Text("Guardar copia $format") }
                TextButton(enabled = !locked, onClick = { edits.clear(); editing = false; status = "Cambios descartados" }) { Text("Descartar cambios") }
            }
        }
        if (busy) CircularProgressIndicator()
        if (status.isNotBlank()) Text(status)
        val sheet = current.sheets[sheetIndex]
        Text("Hoja ${sheetIndex + 1} de ${current.sheets.size}: ${sheet.name}")
        Row {
            TextButton(enabled = sheetIndex > 0 && !locked, onClick = { sheetIndex--; page = 0 }) { Text("Hoja anterior") }
            TextButton(enabled = sheetIndex + 1 < current.sheets.size && !locked, onClick = { sheetIndex++; page = 0 }) { Text("Hoja siguiente") }
        }
        if (current.truncated || sheet.truncated) {
            Text("Vista parcial: máximo 16 hojas, 200 filas, 40 columnas y 2.000 caracteres por celda. Las partes no editadas se conservan.")
        }
        detail?.let { (cell, value) ->
            if (editing) {
                AlertDialog(onDismissRequest = { detail = null }, title = { Text("Editar ${cell.address}") },
                    text = {
                        Column {
                            Text("Los cambios se guardan como copia. Las celdas no compatibles serán rechazadas al guardar.")
                            Row {
                                TextButton(onClick = { numeric = false }) { Text(if (!numeric) "✓ Texto" else "Texto") }
                                TextButton(onClick = { numeric = true }) { Text(if (numeric) "✓ Número" else "Número") }
                            }
                            OutlinedTextField(value = editText, onValueChange = { if (it.length <= 2000) editText = it },
                                label = { Text(if (numeric) "Número (punto decimal)" else "Texto") }, maxLines = 6)
                            if (edits.containsKey(cell)) TextButton(onClick = { edits.remove(cell); detail = null }) { Text("Quitar este cambio") }
                        }
                    },
                    confirmButton = { TextButton(onClick = {
                        try {
                            require(edits.size < 256 || edits.containsKey(cell)) { "Máximo 256 cambios por copia" }
                            val update = XlsxEditor.Edit(cell.sheet, cell.row, cell.column, editText, numeric)
                            XlsxEditor.validateValue(update)
                            edits[cell] = update
                            status = ""; detail = null
                        } catch (e: Exception) { status = e.message ?: "Valor inválido"; detail = null }
                    }) { Text("Aplicar") } },
                    dismissButton = { TextButton(onClick = { detail = null }) { Text("Cancelar") } })
            } else {
                AlertDialog(onDismissRequest = { detail = null }, title = { Text("Celda ${cell.address}") },
                    text = { Column(Modifier.heightIn(max = 350.dp).verticalScroll(rememberScrollState())) {
                        SelectionContainer { Text(value.ifEmpty { "Celda vacía" }) }
                    } },
                    confirmButton = { TextButton(onClick = { detail = null }) { Text("Cerrar") } })
            }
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
                                val cell = SheetCell(sheet.name, row, column)
                                val change = edits[cell]
                                val value = change?.value ?: sheet.rows[row].getOrElse(column) { "" }
                                Text(value,
                                    Modifier.width(cellWidth).border(0.5.dp, if (change == null) outline else MaterialTheme.colorScheme.primary)
                                        .clickable(enabled = !locked, onClickLabel = "Ver celda ${cell.address}") {
                                            detail = cell to value; editText = value; numeric = change?.numeric ?: false
                                        }.padding(4.dp),
                                    fontSize = (14f * zoom).sp, maxLines = 5)
                            }
                        }
                    }
                }
            }
        }
    }
}
