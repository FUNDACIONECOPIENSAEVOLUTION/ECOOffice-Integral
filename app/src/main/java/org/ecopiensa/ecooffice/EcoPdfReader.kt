package org.ecopiensa.ecooffice

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun EcoPdfReader(uri: Uri) {
    val resolver = LocalContext.current.contentResolver
    var index by remember(uri) { mutableStateOf(0) }
    var zoom by remember(uri) { mutableStateOf(1f) }
    var count by remember(uri) { mutableStateOf(0) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri, index) {
        bitmap = null
        error = null
        try {
            val result = withContext(Dispatchers.IO) {
                val fd = resolver.openFileDescriptor(uri, "r") ?: throw IllegalStateException("Documento inaccesible")
                val renderer = try { PdfRenderer(fd) } catch (e: Exception) { fd.close(); throw e }
                renderer.use { pdf ->
                    require(pdf.pageCount > 0) { "PDF vacío" }
                    pdf.openPage(index.coerceIn(0, pdf.pageCount - 1)).use { page ->
                        val scale = minOf(1600f / maxOf(page.width, page.height), 2f)
                        val image = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                        image.eraseColor(android.graphics.Color.WHITE)
                        page.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        pdf.pageCount to image
                    }
                }
            }
            count = result.first
            bitmap = result.second
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { error = "No se pudo leer el PDF: " + (e.message ?: "error de acceso") }
    }
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick={index--}, enabled=index>0) { Text("Anterior") }
        OutlinedButton(onClick={index++}, enabled=index+1<count) { Text("Siguiente") }
    }
    Text("Página ${index+1} de ${if(count>0) count.toString() else "…"}")
    Row {
        TextButton(onClick={zoom=(zoom-0.25f).coerceAtLeast(1f)}) { Text("− Zoom") }
        TextButton(onClick={zoom=(zoom+0.25f).coerceAtMost(3f)}) { Text("+ Zoom") }
    }
    val image=bitmap
    if(image!=null) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val w=maxWidth*zoom
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                Image(image.asImageBitmap(), "Página ${index+1}", Modifier.requiredWidth(w).height(w*image.height.toFloat()/image.width))
            }
        }
    } else if(error!=null) Text(error!!) else CircularProgressIndicator()
}
