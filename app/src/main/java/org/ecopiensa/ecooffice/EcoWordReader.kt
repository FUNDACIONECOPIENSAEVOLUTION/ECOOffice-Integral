package org.ecopiensa.ecooffice

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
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
internal fun EcoWordReader(uri: Uri, zoom: Float = 1f, odt: Boolean = false,pageDark:Boolean=false) {
    val resolver = LocalContext.current.contentResolver
    var value by remember(uri) { mutableStateOf<List<String>?>(null) }
    var failure by remember(uri) { mutableStateOf<String?>(null) }
    LaunchedEffect(uri) {
        try {
            value = withContext(Dispatchers.IO) {
                val input = resolver.openInputStream(uri) ?: throw IllegalStateException("Sin acceso al documento")
                NativeCore.paginateSafe(input.use { if (odt) readOdtText(it) else readDocxText(it) })
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { failure = e.message ?: "Error de lectura" }
    }
    Text(if (odt) "EcoWord · Vista de texto ODT" else "EcoWord · Vista de texto DOCX")
    Text("Vista paginada aproximada A4 · solo texto. No reproduce el formato original.")
    if (failure != null) Text("No se pudo abrir: " + failure)
    else if (value == null) CircularProgressIndicator()
    else Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        value!!.forEachIndexed { index, page ->
            BoxWithConstraints(Modifier.fillMaxWidth().background((if(pageDark) Color(0xFF303134) else Color.White))) {
                val pageWidth=maxWidth
                Column(Modifier.fillMaxWidth().heightIn(min=pageWidth*1.414f).padding(horizontal=pageWidth*0.09f,vertical=pageWidth*0.08f)) {
                    SelectionContainer { Text(page.ifBlank { " " },color=(if(pageDark) Color(0xFFE8EAED) else Color.Black),fontSize=(12f*zoom).sp,lineHeight=(17f*zoom).sp) }
                    Spacer(Modifier.height(12.dp))
                    Text("Página ${index+1}",color=(if(pageDark) Color.LightGray else Color.DarkGray),fontSize=(10f*zoom).sp,modifier=Modifier.align(Alignment.CenterHorizontally))
                }
            }
        }
    }
}
