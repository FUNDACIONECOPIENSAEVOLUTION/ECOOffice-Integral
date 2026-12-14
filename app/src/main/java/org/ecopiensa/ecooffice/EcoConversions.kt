package org.ecopiensa.ecooffice

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

internal object EcoConversions {
    fun imagesToPdf(resolver: ContentResolver, images: List<Uri>, target: Uri) {
        require(images.isNotEmpty() && images.size <= 100)
        require(target !in images) { "El destino no puede ser una imagen original" }
        val doc = PdfDocument()
        val retained = mutableListOf<Bitmap>()
        try {
            images.forEachIndexed { index, uri ->
                val bitmap = if (android.os.Build.VERSION.SDK_INT >= 28) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                        val ratio = minOf(1f, minOf(1800f, 6000f / kotlin.math.sqrt(images.size.toFloat())) / maxOf(info.size.width, info.size.height))
                        decoder.setTargetSize((info.size.width * ratio).toInt().coerceAtLeast(1), (info.size.height * ratio).toInt().coerceAtLeast(1))
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                } else {
                    val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
                    require(opts.outWidth > 0 && opts.outHeight > 0)
                    var sample = 1
                    while (maxOf(opts.outWidth, opts.outHeight) / sample > minOf(1800f, 6000f / kotlin.math.sqrt(images.size.toFloat()))) sample *= 2
                    opts.inJustDecodeBounds = false
                    opts.inSampleSize = sample
                    resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
                        ?: throw IllegalArgumentException("Imagen ilegible")
                }
                retained.add(bitmap)
                run {
                    val page = doc.startPage(PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, index + 1).create())
                    try { page.canvas.drawBitmap(bitmap, null, Rect(0, 0, bitmap.width, bitmap.height), null) }
                    finally { doc.finishPage(page) }
                }
            }
            val out = resolver.openOutputStream(target, "wt") ?: throw IllegalStateException("Sin acceso de escritura")
            out.use { doc.writeTo(it) }
        } finally { doc.close(); retained.forEach { it.recycle() } }
    }

    fun pdfToImages(resolver: ContentResolver, source: Uri, target: Uri) {
        require(source != target)
        val fd = resolver.openFileDescriptor(source, "r") ?: throw IllegalArgumentException("PDF inaccesible")
        val renderer = try { PdfRenderer(fd) } catch (e: Exception) { fd.close(); throw e }
        renderer.use { pdf ->
            require(pdf.pageCount in 1..300) { "Máximo 300 páginas por conversión" }
            val out = resolver.openOutputStream(target, "wt") ?: throw IllegalStateException("Sin acceso de escritura")
            ZipOutputStream(out).use { zip ->
                for (i in 0 until pdf.pageCount) {
                    pdf.openPage(i).use { page ->
                        val scale = minOf(2f, 1800f / maxOf(page.width, page.height))
                        val bitmap = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                        try {
                            bitmap.eraseColor(android.graphics.Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            zip.putNextEntry(ZipEntry("pagina-%04d.png".format(i+1)))
                            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, zip))
                            zip.closeEntry()
                        } finally { bitmap.recycle() }
                    }
                }
            }
        }
    }
}

@Composable
internal fun EcoConvertPanel() {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var images by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pdf by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { target ->
        if (target != null && images.isNotEmpty()) {
            val sources = images.toList()
            busy = true
            scope.launch {
                try { withContext(Dispatchers.IO) { EcoConversions.imagesToPdf(resolver, sources, target) }; status = "PDF guardado" }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { status = "Error: " + e.message + ". La salida puede estar incompleta." }
                finally { busy = false }
            }
        }
    }
    val saveZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { target ->
        val source = pdf
        if (target != null && source != null) {
            busy = true
            scope.launch {
                try { withContext(Dispatchers.IO) { EcoConversions.pdfToImages(resolver, source, target) }; status = "Imágenes PNG guardadas en ZIP" }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { status = "Error: " + e.message + ". La salida puede estar incompleta." }
                finally { busy = false }
            }
        }
    }
    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { selected ->
        images = selected
        if (selected.isNotEmpty()) savePdf.launch("ECOOffice-imagenes.pdf")
    }
    val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { selected ->
        pdf = selected
        if (selected != null) saveZip.launch("ECOOffice-paginas.zip")
    }
    Text("EcoConvert · Sin conexión")
    OutlinedButton(enabled=!busy, onClick={pickImages.launch(arrayOf("image/*"))}) { Text("Imágenes a PDF") }
    OutlinedButton(enabled=!busy, onClick={pickPdf.launch(arrayOf("application/pdf"))}) { Text("PDF a imágenes PNG (ZIP)") }
    if (busy) CircularProgressIndicator()
    if (status.isNotBlank()) Text(status)
}
