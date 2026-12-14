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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.CircleShape
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.Image
import android.graphics.BitmapFactory

private val forest = Color(0xFF0C281F)
private val green = Color(0xFF20D88A)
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
        Intent.ACTION_VIEW -> incoming.data
        Intent.ACTION_SEND -> {
            @Suppress("DEPRECATION")
            incoming.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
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
    MaterialTheme(colorScheme=darkColorScheme(primary=green,background=forest,surface=panel,onBackground=white,onSurface=white)) {
      var radial by remember { mutableStateOf(false) }
      var dialog by remember { mutableStateOf("") }
      Column(Modifier.fillMaxSize().background(forest).systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
          Image(painterResource(R.drawable.foundation_logo),"Fundación Ecopiensa Evolution",modifier=Modifier.size(48.dp))
          Spacer(Modifier.width(12.dp))
          Column { Text("ECOOffice",fontSize=27.sp,fontWeight=FontWeight.Bold); Text("Integral · Fundación Ecopiensa Evolution",fontSize=11.sp,color=green) }
        }
        Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(24.dp)) {
          Column(Modifier.fillMaxWidth().padding(22.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
             Text("Tu oficina en una aplicación",fontWeight=FontWeight.Bold,fontSize=20.sp)
             Text("Abrir, visualizar y compartir archivos; núcleo Rust nativo. Las funciones avanzadas se incorporarán por etapas.",fontSize=13.sp)
             Button(onClick={opener.launch(arrayOf("*/*"))},colors=ButtonDefaults.buttonColors(containerColor=green,contentColor=forest)) {
                Icon(Icons.Default.FolderOpen,null); Spacer(Modifier.width(8.dp)); Text("Abrir archivo")
             }
          }
        }
        if(chosen!=null) {
          Card(colors=CardDefaults.cardColors(containerColor=panel),shape=RoundedCornerShape(22.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
              Text(displayName, fontWeight=FontWeight.SemiBold,modifier=Modifier.pointerInput(displayName) { detectTapGestures(onLongPress={radial=true},onDoubleTap={radial=true}) })
              Text("Tipo: "+NativeCore.classifySafe(displayName),fontSize=12.sp,color=green)
              Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick={radial=true}) { Text("Menú radial") }
                OutlinedButton(onClick={
                   val share=Intent(Intent.ACTION_SEND).apply {
                       type=contentResolver.getType(chosen!!) ?: "*/*"
                       putExtra(Intent.EXTRA_STREAM,chosen)
                       addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                   }
                   startActivity(Intent.createChooser(share,"Compartir"))
                }) { Text("Compartir") }
              }
              FilePreview(chosen!!,displayName)
            }
          }
        } else {
          Text("Mantén pulsado o toca dos veces un archivo para abrir el menú radial.",fontSize=13.sp,color=Color(0xFFB2D5C5))
        }
        Text("Herramientas",fontWeight=FontWeight.SemiBold,fontSize=19.sp)
        listOf("Documentos Word / ODT","Hojas Excel / CSV","Presentaciones","PDF","Escáner y OCR","Conversión de formatos").forEach { title ->
          Row(Modifier.fillMaxWidth().background(panel,RoundedCornerShape(14.dp)).clickable {
             if(title.startsWith("Escáner")) dialog="OCR pendiente: por ahora puedes importar una imagen desde el selector de archivos."
             else if(title.startsWith("Conversión")) dialog="La conversión aún no está implementada en esta versión."
             else opener.launch(arrayOf("*/*"))
          }.padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
             Icon(Icons.Default.Description,null,tint=green); Spacer(Modifier.width(12.dp)); Text(title)
          }
        }
      }
      if(radial) AlertDialog(onDismissRequest={radial=false},title={Text("Acciones rápidas")},text={
        BoxWithConstraints(Modifier.fillMaxWidth().height(270.dp)) { val radius = (maxWidth / 2 - 42.dp).coerceAtMost(92.dp); val actions = listOf("Vista previa","Compartir","Información"); actions.forEachIndexed { index, op -> val angle = (index * 120 - 90) * Math.PI / 180;
          FilledTonalButton(modifier=Modifier.align(Alignment.Center).offset(x=radius*cos(angle).toFloat(),y=radius*sin(angle).toFloat()),onClick={
            radial=false
            if(op=="Compartir" && chosen!=null) {
              val share=Intent(Intent.ACTION_SEND).apply { type=contentResolver.getType(chosen!!) ?: "*/*"; putExtra(Intent.EXTRA_STREAM,chosen); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
              startActivity(Intent.createChooser(share,"Compartir"))
            } else if(op.contains("próximamente")) dialog="Función planificada; todavía no está disponible."
            else if(op=="Información") dialog=displayName+" · "+NativeCore.classifySafe(displayName)
          }) { Text(op) }
        } }
      },confirmButton={TextButton(onClick={radial=false}) { Text("Cerrar") }})
      if(dialog.isNotBlank()) AlertDialog(onDismissRequest={dialog=""},title={Text("ECOOffice")},text={Text(dialog)},confirmButton={TextButton(onClick={dialog=""}){Text("Entendido")}})
    }
   }
 }
}

@Composable private fun FilePreview(uri: Uri,name: String) {
 val ctx=LocalContext.current
 val lower=name.lowercase()
 when {
   lower.endsWith(".txt") || lower.endsWith(".csv") || lower.endsWith(".md") -> {
     val value=remember(uri) { runCatching { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText().take(12000) } ?: "" }.getOrDefault("No se pudo leer") }
     Text(value,fontSize=12.sp,maxLines=14)
   }
   lower.endsWith(".pdf") -> {
      val page=remember(uri) { runCatching {
        ctx.contentResolver.openFileDescriptor(uri,"r")?.use { fd ->
          PdfRenderer(fd).use { renderer ->
            if(renderer.pageCount>0) renderer.openPage(0).use { p ->
              android.graphics.Bitmap.createBitmap(p.width,p.height,android.graphics.Bitmap.Config.ARGB_8888).also { bmp ->
                p.render(bmp,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
              }
            } else null
          }
        }
      }.getOrNull() }
      if(page!=null) Image(page.asImageBitmap(),"Primera página PDF",modifier=Modifier.fillMaxWidth().heightIn(max=350.dp)) else Text("No se pudo visualizar el PDF.")
   }
   lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> {
      val bitmap=remember(uri) { runCatching { ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }.getOrNull() }
      if(bitmap!=null) Image(bitmap.asImageBitmap(),"Imagen",modifier=Modifier.fillMaxWidth().heightIn(max=350.dp)) else Text("No se pudo abrir la imagen.")
   }
   else -> Text("Archivo seleccionado. Visor y editor de este formato pendientes de integración.",fontSize=12.sp)
 }
}
