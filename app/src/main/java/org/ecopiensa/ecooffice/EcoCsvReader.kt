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
    val context = LocalContext.current
    val resolver = context.contentResolver
    val store = remember(uri) {
        val key = java.security.MessageDigest.getInstance("SHA-256")
            .digest(uri.toString().toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
        android.util.AtomicFile(java.io.File(context.noBackupFilesDir, "csv-draft-$key"))
    }
    val scope = rememberCoroutineScope()
    var separator by remember(uri) { mutableStateOf(',') }
    var data by remember(uri, separator) { mutableStateOf<CsvPreview?>(null) }
    var error by remember(uri, separator) { mutableStateOf<String?>(null) }
    var draft by remember(uri) { mutableStateOf<List<List<String>>?>(null) }
    var pending by remember(uri) { mutableStateOf<CsvCopy?>(null) }
    var editingCell by remember(uri, separator) { mutableStateOf<Pair<Int,Int>?>(null) }
    var cellText by remember(uri, separator) { mutableStateOf("") }
    var page by remember(uri, separator) { mutableStateOf(0) }
    var busy by remember(uri) { mutableStateOf(false) }
    var status by remember(uri) { mutableStateOf("") }
    var recoveryChecked by remember(uri) { mutableStateOf(false) }
    fun persist(rows: List<List<String>>): Boolean {
        return try {
            val bytes = CsvSave.encode(rows, separator)
            val stream = store.startWrite()
            try {
                stream.write(separator.code)
                stream.write(bytes)
                store.finishWrite(stream)
            } catch (e: Exception) {
                store.failWrite(stream)
                throw e
            }
            draft = rows
            true
        } catch (e: Exception) {
            status = "No se guardó el borrador: " + e.message
            false
        }
    }
    LaunchedEffect(uri) {
        try {
            val recovered = withContext(Dispatchers.IO) {
                store.openRead().use { input ->
                    val sep = input.read().toChar()
                    require(sep == ',' || sep == ';')
                    val result = readCsvPreview(input.bufferedReader(), sep)
                    require(!result.truncated)
                    CsvCopy(result.rows, sep)
                }
            }
            separator = recovered.separator
            draft = recovered.rows
            status = "Borrador local recuperado"
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: java.io.FileNotFoundException) { /* no draft */ }
        catch (e: Exception) { status = "No se pudo recuperar el borrador: " + e.message }
        finally { recoveryChecked = true }
    }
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
    val locked = !recoveryChecked || busy || draft != null || pending != null
    Text("EcoExcel · CSV")
    Row {
        TextButton(enabled = !locked, onClick = { separator = ',' }) { Text(if (separator == ',') "✓ Coma" else "Coma") }
        TextButton(enabled = !locked, onClick = { separator = ';' }) { Text(if (separator == ';') "✓ Punto y coma" else "Punto y coma") }
    }
    if (error != null) Text(error!!)
    if (draft == null && preview == null) {
        if (error == null) CircularProgressIndicator()
        if (status.isNotEmpty()) Text(status)
    } else {
        if (preview?.truncated == true && draft == null) Text("Vista parcial: máximo 200 filas y 500.000 caracteres. Edición deshabilitada para evitar pérdida de datos.")
        if (recoveryChecked && draft == null && preview != null && !preview.truncated) {
            OutlinedButton(enabled = !busy, onClick = { if (persist(preview.rows.map { it.toList() })) { page = 0; status = "" } }) { Text("Editar copia") }
        }
        val rows = draft ?: preview?.rows.orEmpty()
        val columns = rows.maxOfOrNull { it.size } ?: 0
        if (draft != null) {
            Text("Edición local de una copia. Borrador local automático; guarde una copia para exportar; las fórmulas se conservan como texto CSV y otro programa puede interpretarlas.")
            Row {
                TextButton(enabled = !busy && rows.size < CsvSave.MAX_ROWS, onClick = {
                    if (persist(rows + listOf(List(maxOf(1, columns)) { "" }))) page = rows.size / 20
                }) { Text("Añadir fila") }
                TextButton(enabled = !busy && rows.isNotEmpty() && columns < CsvSave.MAX_COLUMNS, onClick = {
                    persist(rows.map { it + List(columns + 1 - it.size) { "" } })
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
                TextButton(enabled = !busy && pending == null, onClick = { store.delete(); draft = null; page = 0; status = "Copia de edición descartada" }) { Text("Descartar") }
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
                            try { if (persist(changed)) status = "" }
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
