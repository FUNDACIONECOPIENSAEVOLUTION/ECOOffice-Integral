package org.ecopiensa.ecooffice

import android.net.Uri
import android.util.Xml
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.util.zip.ZipInputStream
import java.io.ByteArrayOutputStream

internal fun readDocxText(input: java.io.InputStream): String {
    val limit = 8 * 1024 * 1024
    val xml = ZipInputStream(input).use { zip ->
        var total = 0
        var found: ByteArray? = null
        while (true) {
            val entry = zip.nextEntry ?: break
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val n = zip.read(buf)
                if (n < 0) break
                total += n
                require(total <= 32 * 1024 * 1024) { "Documento demasiado grande para vista de texto" }
                if (entry.name == "word/document.xml") {
                    require(out.size() + n <= limit) { "XML demasiado grande" }
                    out.write(buf, 0, n)
                }
            }
            if (entry.name == "word/document.xml") { found = out.toByteArray(); break }
        }
        found ?: throw IllegalArgumentException("DOCX sin documento principal")
    }
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
    parser.setInput(xml.inputStream(), null)
    val result = StringBuilder()
    val ns = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    while (parser.eventType != XmlPullParser.END_DOCUMENT) {
        if (parser.namespace == ns) {
            if (parser.eventType == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "t" -> result.append(parser.nextText())
                    "tab" -> result.append('\t')
                    "br" -> result.append('\n')
                }
            } else if (parser.eventType == XmlPullParser.END_TAG && parser.name == "p") result.append('\n')
        }
        require(result.length <= 500000) { "Texto demasiado extenso para esta vista" }
        parser.next()
    }
    return result.toString()
}

@Composable
internal fun EcoWordReader(uri: Uri, zoom: Float = 1f, odt: Boolean = false) {
    val resolver = LocalContext.current.contentResolver
    var value by remember(uri) { mutableStateOf<String?>(null) }
    var failure by remember(uri) { mutableStateOf<String?>(null) }
    LaunchedEffect(uri) {
        try {
            value = withContext(Dispatchers.IO) {
                val input = resolver.openInputStream(uri) ?: throw IllegalStateException("Sin acceso al documento")
                input.use { if (odt) readOdtText(it) else readDocxText(it) }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { failure = e.message ?: "Error de lectura" }
    }
    Text(if (odt) "EcoWord · Vista de texto ODT" else "EcoWord · Vista de texto DOCX")
    Text("Solo lectura. No reproduce el diseño, imágenes ni formato original.")
    if (failure != null) Text("No se pudo abrir: " + failure)
    else if (value == null) CircularProgressIndicator()
    else SelectionContainer { Text(value!!.ifBlank { "Documento sin texto" }, fontSize = (16f * zoom).sp, lineHeight = (23f * zoom).sp) }
}
