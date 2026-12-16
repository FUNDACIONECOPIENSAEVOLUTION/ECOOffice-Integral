package org.ecopiensa.ecooffice

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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

private data class CsvCopy(val rows: List<List<String>>, val separator: Char)

@Composable
internal fun EcoCsvReader(uri: Uri, zoom: Float) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var separator by remember(uri) { mutableStateOf(',') }
    var data by remember(uri, separator) { mutableStateOf<CsvPreview?>(null) }
    var error by remember(uri, separator) { mutableStateOf<String?>(null) }
    var draft by remember(uri, separator) { mutableStateOf<List<List<String>>?>(null) }
    var pending by remember(uri) { mutableStateOf<CsvCopy?>(null) }
    var editingCell by remember(uri, separator) { mutableStateOf<Pair<Int,Int>?>(null) }
    var cellText by remember(uri, separator) { mutableStateOf("") }
    var page by remember(uri, separator) { mutableStateOf(0) }
    var busy by remember(uri) { mutableStateOf(false) }
    var status by remember(uri) { mutableStateOf("") }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { target ->
        val copy = pending
        pending = null
        if (target != null && copy != null) {
            if (target == uri) status = "Elija un archivo diferente del original."
            else {
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            val bytes = CsvSave.encode(copy.rows, copy.separator)
                            val output = resolver.openOutputStream(target, "wt") ?: error("Sin acceso al destino")
                            output.use { it.write(bytes) }
                        }
                        status = "Copia CSV guardada. Archivo original sin modificar."
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (e: Exception) { status = "Error al guardar: " + e.message + ". Compruebe la copia de destino." }
                    finally { busy = false }
                }
            }
        }
    }
    LaunchedEffect(uri, separator) {
        try {
            data = withContext(Dispatchers.IO) {
                val stream = resolver.openInputStream(uri) ?: throw IllegalStateException("Sin acceso al archivo")
                stream.bufferedReader().use { readCsvPreview(it, separator) }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { error = e.message ?: "Error de lectura" }
    }
    val preview = data
    val locked = busy || draft != null || pending != null
    Text("EcoExcel · CSV")
    Row {
        TextButton(enabled = !locked, onClick = { separator = ',' }) { Text(if (separator == ',') "✓ Coma" else "Coma") }
        TextButton(enabled = !locked, onClick = { separator = ';' }) { Text(if (separator == ';') "✓ Punto y coma" else "Punto y coma") }
    }
    if (error != null) Text(error!!)
    else if (preview == null) CircularProgressIndicator()
    else {
        if (preview.truncated) Text("Vista parcial: máximo 200 filas y 500.000 caracteres. Edición deshabilitada para evitar pérdida de datos.")
        if (draft == null && !preview.truncated) {
            OutlinedButton(enabled = !busy, onClick = { draft = preview.rows.map { it.toList() }; page = 0; status = "" }) { Text("Editar copia") }
        }
        val rows = draft ?: preview.rows
        val columns = rows.maxOfOrNull { it.size } ?: 0
        if (draft != null) {
            Text("Edición local de una copia. Guarde antes de cerrar; las fórmulas se conservan como texto CSV y otro programa puede interpretarlas.")
            Row {
                TextButton(enabled = !busy && rows.size < CsvSave.MAX_ROWS, onClick = {
                    draft = rows + listOf(List(maxOf(1, columns)) { "" })
                    page = rows.size / 20
                }) { Text("Añadir fila") }
                TextButton(enabled = !busy && rows.isNotEmpty() && columns < CsvSave.MAX_COLUMNS, onClick = {
                    draft = rows.map { it + List(columns + 1 - it.size) { "" } }
                }) { Text("Añadir columna") }
            }
            Row {
                Button(enabled = !busy && pending == null, onClick = {
                    try {
                        CsvSave.encode(rows, separator)
                        pending = CsvCopy(rows.map { it.toList() }, separator)
                        save.launch("ECOOffice-copia.csv")
                    } catch (e: IllegalArgumentException) { status = e.message ?: "CSV no válido" }
                }) { Text("Guardar copia") }
                TextButton(enabled = !busy && pending == null, onClick = { draft = null; page = 0; status = "Copia de edición descartada" }) { Text("Descartar") }
            }
        }
        if (busy) CircularProgressIndicator()
        if (status.isNotEmpty()) Text(status)
        val selected = editingCell
        if (selected != null) {
            AlertDialog(onDismissRequest = { editingCell = null },
                title = { Text("Fila ${selected.first + 1}, columna ${selected.second + 1}") },
                text = {
                    OutlinedTextField(value = cellText, onValueChange = { if (it.length <= 50000 || it.length < cellText.length) cellText = it },
                        label = { Text("Valor de la celda") }, maxLines = 8)
                },
                confirmButton = {
                    TextButton(onClick = {
                        val old = draft
                        if (old != null && selected.first in old.indices && selected.second < CsvSave.MAX_COLUMNS) {
                            val changed = old.mapIndexed { i, row ->
                                if (i != selected.first) row
                                else row.toMutableList().apply {
                                    while (size <= selected.second) add("")
                                    this[selected.second] = cellText
                                }.toList()
                            }
                            try { CsvSave.encode(changed, separator); draft = changed; status = "" }
                            catch (e: IllegalArgumentException) { status = e.message ?: "La copia supera los límites" }
                        }
                        editingCell = null
                    }) { Text("Aplicar") }
                },
                dismissButton = { TextButton(onClick = { editingCell = null }) { Text("Cancelar") } })
        }
        if (rows.isEmpty()) Text("Archivo vacío")
        else {
            val start = page * 20
            val end = minOf(start + 20, rows.size)
            Text("Filas ${start + 1}–$end de ${rows.size}")
            Row {
                TextButton(enabled = page > 0, onClick = { page-- }) { Text("Anteriores") }
                TextButton(enabled = end < rows.size, onClick = { page++ }) { Text("Siguientes") }
            }
            val scroll = rememberScrollState()
            SelectionContainer {
                Column(Modifier.horizontalScroll(scroll)) {
                    Row {
                        Text("#", Modifier.width(44.dp).padding(4.dp))
                        repeat(columns) { Text((it + 1).toString(), Modifier.width(120.dp * zoom).padding(4.dp)) }
                    }
                    for (index in start until end) {
                        val row = rows[index]
                        Row {
                            Text((index + 1).toString(), Modifier.width(44.dp).padding(4.dp))
                            repeat(columns) { c ->
                                val value = row.getOrElse(c) { "" }
                                val editModifier = if (draft != null && !busy) Modifier.clickable(onClickLabel = "Editar fila ${index + 1}, columna ${c + 1}") {
                                    cellText = value; editingCell = index to c
                                } else Modifier
                                Text(value, Modifier.width(120.dp * zoom).border(0.5.dp, MaterialTheme.colorScheme.outline)
                                    .then(editModifier).padding(4.dp), fontSize = (14f * zoom).sp, maxLines = 5)
                            }
                        }
                    }
                }
            }
        }
    }
}
