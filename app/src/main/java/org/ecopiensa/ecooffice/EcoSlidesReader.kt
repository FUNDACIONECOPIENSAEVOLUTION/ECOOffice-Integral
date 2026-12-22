package org.ecopiensa.ecooffice
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

internal fun readSlides(input: InputStream, odp:Boolean): List<String> = SlidesPreview.read(input, odp)

@Composable internal fun EcoSlidesReader(uri:Uri,zoom:Float,odp:Boolean,pageDark:Boolean=false) {
    val resolver=LocalContext.current.contentResolver
    var slides by remember(uri,odp){mutableStateOf<List<String>?>(null)}
    var error by remember(uri){mutableStateOf<String?>(null)}
    LaunchedEffect(uri,odp) {
        try { slides=withContext(Dispatchers.IO){ (resolver.openInputStream(uri) ?: error("Archivo inaccesible")).use { readSlides(it,odp) } } }
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:Exception){error=e.message ?: "Error de lectura"}
    }
    Text("EcoSlides · Vista de texto por diapositiva")
    Text("Conserva el orden de diapositivas. No reproduce imágenes, diseño ni animaciones.")
    if(error!=null) Text(error!!) else if(slides==null) CircularProgressIndicator()
    else Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        slides!!.forEachIndexed { i,s ->
            BoxWithConstraints(Modifier.fillMaxWidth().background((if(pageDark) Color(0xFF303134) else Color.White))) {
                Column(Modifier.fillMaxWidth().heightIn(min=maxWidth*0.5625f).padding(16.dp)) {
                    Text("Diapositiva ${i+1}",color=(if(pageDark) Color.LightGray else Color.DarkGray),fontSize=(12f*zoom).sp)
                    SelectionContainer { Text(s.ifBlank{"Sin texto"},color=(if(pageDark) Color(0xFFE8EAED) else Color.Black),fontSize=(16f*zoom).sp) }
                }
            }
        }
    }
}
