package org.ecopiensa.ecooffice

import android.net.Uri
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
import kotlinx.coroutines.withContext

@Composable
internal fun EcoCsvReader(uri: Uri, zoom: Float) {
    val resolver = LocalContext.current.contentResolver
    var separator by remember(uri) { mutableStateOf(',') }
    var data by remember(uri, separator) { mutableStateOf<CsvPreview?>(null) }
    var error by remember(uri, separator) { mutableStateOf<String?>(null) }
    LaunchedEffect(uri, separator) {
        try {
            data = withContext(Dispatchers.IO) {
                val stream = resolver.openInputStream(uri) ?: throw IllegalStateException("Sin acceso al archivo")
                stream.bufferedReader().use { readCsvPreview(it, separator) }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { error = e.message ?: "Error de lectura" }
    }
    Text("EcoExcel · CSV de solo lectura")
    Row {
        TextButton(onClick = { separator = ',' }) { Text(if (separator == ',') "✓ Coma" else "Coma") }
        TextButton(onClick = { separator = ';' }) { Text(if (separator == ';') "✓ Punto y coma" else "Punto y coma") }
    }
    val preview = data
    if (error != null) Text(error!!)
    else if (preview == null) CircularProgressIndicator()
    else {
        if (preview.truncated) Text("Vista parcial: máximo 200 filas y 500.000 caracteres.")
        if (preview.rows.isEmpty()) Text("Archivo vacío")
        val columns = preview.rows.maxOfOrNull { it.size } ?: 0
        val scroll = rememberScrollState()
        SelectionContainer {
            Column(Modifier.horizontalScroll(scroll)) {
                Row {
                    Text("#", Modifier.width(44.dp).padding(4.dp))
                    repeat(columns) { Text((it + 1).toString(), Modifier.width(120.dp * zoom).padding(4.dp)) }
                }
                preview.rows.forEachIndexed { index, row ->
                    Row {
                        Text((index + 1).toString(), Modifier.width(44.dp).padding(4.dp))
                        repeat(columns) { c ->
                            Text(row.getOrElse(c) { "" }, Modifier.width(120.dp * zoom).border(0.5.dp, MaterialTheme.colorScheme.outline).padding(4.dp), fontSize = (14f * zoom).sp, maxLines = 5)
                        }
                    }
                }
            }
        }
    }
}
