package org.ecopiensa.ecooffice

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.selection.SelectionContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.CircleShape
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.Image
import android.graphics.BitmapFactory

private val forest = Color(0xFF0C281F)
private val green = Color(0xFFB5F58A)
private val panel = Color(0xFF153B2E)
private val white = Color(0xFFF3FFF8)

class MainActivity : ComponentActivity() {
 private var chosen by mutableStateOf<Uri?>(null)
 private var displayName by mutableStateOf("Ningún documento seleccionado")
 private val opener = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
   if (uri != null) {
      chosen = uri
      runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
      displayName = queryName(uri)
   }
 }
 private fun queryName(uri: Uri): String {
    contentResolver.query(uri,null,null,null,null)?.use { c ->
      val i=c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
      if(i>=0 && c.moveToFirst()) return c.getString(i)
    }
    return uri.lastPathSegment ?: "Documento"
 }

 private fun receiveExternalDocument(incoming: Intent?) {
    if (incoming == null) return

    val uri: Uri? = when (incoming.action) {
        Intent.ACTION_VIEW -> incoming.data ?: incoming.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        Intent.ACTION_SEND -> {
            @Suppress("DEPRECATION")
            incoming.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: incoming.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        }
        else -> null
    }

    if (uri != null && uri.scheme == "content") {
        chosen = uri
        displayName = runCatching {
            queryName(uri)
        }.getOrDefault("Documento")
    }
 }

 override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    receiveExternalDocument(intent)
 }

 override fun onCreate(savedInstanceState: Bundle?) {
   super.onCreate(savedInstanceState)
   receiveExternalDocument(intent)
   setContent {
    MaterialTheme(colorScheme=darkColorScheme(primary=green,onPrimary=forest,primaryContainer=Color(0xFF245B40),onPrimaryContainer=white,secondary=Color(0xFFFFDC80),onSecondary=forest,secondaryContainer=Color(0xFF285342),onSecondaryContainer=white,tertiary=Color(0xFFFFDC80),onTertiary=forest,background=forest,surface=panel,onBackground=white,onSurface=white,surfaceVariant=Color(0xFF25473A),onSurfaceVariant=Color(0xFFE4F4EA),outline=Color(0xFFABC7B7))) {
      androidx.compose.runtime.CompositionLocalProvider(LocalContentColor provides white) {
      var radial by remember { mutableStateOf(false) }
      var dialog by remember { mutableStateOf("") }
      var ink by remember { mutableStateOf(false) }
      var scanner by remember { mutableStateOf(false) }
      if(scanner) EcoScanDialog {scanner=false}
      if(ink) EcoInkDialog { ink=false }
      val openUri = chosen
      EcoUpdateOnOpen(openUri)
      val prefs=remember { getSharedPreferences("ecooffice_display",MODE_PRIVATE) }
      var pageMode by remember { mutableStateOf(prefs.getString("pageMode","Claro") ?: "Claro") }
      val pageDark=pageMode=="Oscuro" || (pageMode=="Sistema" && isSystemInDarkTheme())
      if(openUri != null) {
        androidx.activity.compose.BackHandler { chosen=null; displayName="Ningún documento seleccionado" }
        Column(Modifier.fillMaxSize().background(forest).systemBarsPadding()) {
          Row(Modifier.fillMaxWidth().padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick={chosen=null; displayName="Ningún documento seleccionado"}) { Icon(Icons.Default.ArrowBack,"Cerrar") }
            Text(displayName,modifier=Modifier.weight(1f),maxLines=1)
            TextButton(onClick={pageMode=when(pageMode){"Claro"->"Oscuro";"Oscuro"->"Sistema";else->"Claro"};prefs.edit().putString("pageMode",pageMode).apply()}) { Text(pageMode) }
            if(!displayName.endsWith(".pdf",true) && !displayName.endsWith(".docx",true) && runCatching{contentResolver.getType(openUri)}.getOrNull() !in setOf("application/pdf","application/vnd.openxmlformats-officedocument.wordprocessingml.document")) TextButton(onClick={ink=true}) { Text("Firma PNG") }
            IconButton(onClick={radial=true}) { Icon(Icons.Default.MoreVert,"Acciones") }
          }
          Box(Modifier.weight(1f).fillMaxWidth()) { key(openUri) { DocumentPreview(openUri, displayName,pageDark) } }
        }
      } else Column(Modifier.fillMaxSize().background(forest).systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
          Image(painterResource(R.drawable.foundation_logo),"Fundación Ecopiensa Evolution",modifier=Modifier.size(48.dp))
          Spacer(Modifier.width(12.dp))
          Column { Text("ECOOffice",fontSize=27.sp,fontWeight=FontWeight.Bold); Text("Integral · Fundación Ecopiensa Evolution",fontSize=11.sp,color=green); Text("Versión "+EcoUpdate.installedLabel(this@MainActivity),fontSize=12.sp) }
        }
        if(chosen == null) Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(24.dp)) {
          Column(Modifier.fillMaxWidth().padding(22.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
             Text("Tu oficina en una aplicación",fontWeight=FontWeight.Bold,fontSize=20.sp)
             Text("Abrir, visualizar y compartir archivos; núcleo Rust nativo. Las funciones avanzadas se incorporarán por etapas.",fontSize=13.sp)
             Button(onClick={opener.launch(arrayOf("*/*"))},colors=ButtonDefaults.buttonColors(containerColor=green,contentColor=forest)) {
                Icon(Icons.Default.FolderOpen,null); Spacer(Modifier.width(8.dp)); Text("Abrir archivo")
             }
          }
        }
        if(chosen == null) {
        OutlinedButton(onClick={ink=true}) { Text("EcoInk · Crear firma") }
        EcoUpdatePanel()
        EcoConvertPanel()
        Text("Herramientas",fontWeight=FontWeight.SemiBold,fontSize=19.sp)
        listOf("Documentos Word / ODT","Hojas Excel / CSV","Presentaciones","PDF","Escáner y OCR").forEach { title ->
          Row(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(14.dp)).clickable {
             if(title.startsWith("Escáner")) scanner=true
             else if(title.startsWith("Conversión")) dialog="La conversión aún no está implementada en esta versión."
             else opener.launch(arrayOf("*/*"))
          }.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
             Icon(Icons.Default.Description,null,tint=green); Spacer(Modifier.width(12.dp)); Text(title)
          }
        }
      }
      }
      if(radial) AlertDialog(onDismissRequest={radial=false},title={Text("Acciones rápidas")},text={
        BoxWithConstraints(Modifier.fillMaxWidth().height(270.dp)) { val radius = (maxWidth / 2 - 42.dp).coerceAtMost(92.dp); val actions = listOf("Vista previa","Compartir","Información"); actions.forEachIndexed { index, op -> val angle = (index * 120 - 90) * Math.PI / 180;
          FilledTonalButton(colors=ButtonDefaults.filledTonalButtonColors(containerColor=Color(0xFF285342),contentColor=Color(0xFFFFDC80)),modifier=Modifier.align(Alignment.Center).offset(x=radius*cos(angle).toFloat(),y=radius*sin(angle).toFloat()),onClick={
            radial=false
            if(op=="Compartir" && chosen!=null) {
              val share=Intent(Intent.ACTION_SEND).apply { type=contentResolver.getType(chosen!!) ?: "*/*"; putExtra(Intent.EXTRA_STREAM,chosen); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
              startActivity(Intent.createChooser(share,"Compartir"))
            } else if(op.contains("próximamente")) dialog="Función planificada; todavía no está disponible."
            else if(op=="Información") dialog=displayName+" · "+NativeCore.classifySafe(displayName)
          }) { Text(op,color=Color(0xFFFFDC80)) }
        } }
      },confirmButton={TextButton(onClick={radial=false}) { Text("Cerrar") }})
      if(dialog.isNotBlank()) AlertDialog(onDismissRequest={dialog=""},title={Text("ECOOffice")},text={Text(dialog)},confirmButton={TextButton(onClick={dialog=""}){Text("Entendido")}})
      }
    }
   }
 }
}

@Composable
private fun DocumentPreview(uri: Uri, name: String,pageDark:Boolean) {
    val resolver = LocalContext.current.contentResolver
    val lower = name.lowercase()
    val mime = remember(uri) { runCatching { resolver.getType(uri) }.getOrNull() }
    if (lower.endsWith(".pdf") || mime == "application/pdf") {
        EcoPdfReader(uri,pageDark)
        return
    }
    var zoom by remember(uri) { mutableStateOf(1f) }
    val horizontal = rememberScrollState()
    val vertical = rememberScrollState()
    LaunchedEffect(zoom) { if (zoom == 1f) horizontal.scrollTo(0) }
    Column(Modifier.fillMaxSize()) {
        DocumentZoomBar(zoom, { zoom = it })
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val viewportWidth = maxWidth
            Box(Modifier.fillMaxSize().documentGestures { factor, pan ->
                zoom = documentZoom(zoom, factor)
                horizontal.dispatchRawDelta(-pan.x)
                vertical.dispatchRawDelta(-pan.y)
            }.horizontalScroll(horizontal).verticalScroll(vertical)) {
                Column(Modifier.width(viewportWidth * zoom).padding(12.dp)) {
                    when {
                        lower.endsWith(".pptx") || mime == "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> EcoSlidesReader(uri,zoom,false,pageDark)
                        lower.endsWith(".odp") || mime == "application/vnd.oasis.opendocument.presentation" -> EcoSlidesReader(uri,zoom,true,pageDark)
                        lower.endsWith(".odt") || mime == "application/vnd.oasis.opendocument.text" -> EcoWordReader(uri, zoom, odt = true,pageDark=pageDark)
                        lower.endsWith(".docx") || mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> EcoWordReader(uri, zoom,pageDark=pageDark)
                        lower.endsWith(".xlsx") || mime == "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> EcoSpreadsheetReader(uri,zoom,false)
                        lower.endsWith(".ods") || mime == "application/vnd.oasis.opendocument.spreadsheet" -> EcoSpreadsheetReader(uri,zoom,true)
                        lower.endsWith(".csv") || mime == "text/csv" -> EcoCsvReader(uri, zoom)
                        lower.endsWith(".txt") || lower.endsWith(".md") || mime == "text/plain" -> {
                            var value by remember(uri) { mutableStateOf<String?>(null) }
                            var failure by remember(uri) { mutableStateOf<String?>(null) }
                            var truncated by remember(uri) { mutableStateOf(false) }
                            LaunchedEffect(uri) {
                                try {
                                    val result = withContext(Dispatchers.IO) {
                                        val input = resolver.openInputStream(uri) ?: error("Archivo inaccesible")
                                        input.bufferedReader().use { reader ->
                                            val out = StringBuilder()
                                            val buf = CharArray(4096)
                                            while (out.length <= 500000) {
                                                val n = reader.read(buf, 0, minOf(buf.size, 500001 - out.length))
                                                if (n < 0) break
                                                out.append(buf, 0, n)
                                            }
                                            out.toString()
                                        }
                                    }
                                    truncated = result.length > 500000
                                    value = result.take(500000)
                                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                catch (e: Exception) { failure = e.message ?: "No se pudo leer" }
                            }
                            if (failure != null) Text(failure!!)
                            else if (value == null) CircularProgressIndicator()
                            else {
                                if (truncated) Text("Vista limitada a los primeros 500.000 caracteres.")
                                SelectionContainer { Text(value!!.ifBlank { "Archivo vacío" }, fontSize = (15f * zoom).sp, lineHeight = (21f * zoom).sp) }
                            }
                        }
                        lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || mime?.startsWith("image/") == true -> {
                            var bitmap by remember(uri) { mutableStateOf<android.graphics.Bitmap?>(null) }
                            var failed by remember(uri) { mutableStateOf(false) }
                            LaunchedEffect(uri) {
                                try {
                                    bitmap = withContext(Dispatchers.IO) {
                                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                                        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Imagen inválida" }
                                        var sample = 1
                                        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 4096) sample *= 2
                                        resolver.openInputStream(uri)?.use {
                                            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                                        }
                                    }
                                    failed = bitmap == null
                                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                catch (e: Exception) { failed = true }
                            }
                            val image = bitmap
                            if (image != null) Image(image.asImageBitmap(), "Imagen", Modifier.fillMaxWidth().aspectRatio(image.width.toFloat() / image.height))
                            else if (failed) Text("No se pudo abrir la imagen.")
                            else CircularProgressIndicator()
                        }
                        else -> Text("Visor y editor de este formato pendientes de integración.")
                    }
                }
            }
        }
    }
}
