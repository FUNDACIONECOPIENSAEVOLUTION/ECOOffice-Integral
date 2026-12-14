package org.ecopiensa.ecooffice

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Composable
internal fun EcoPdfReader(uri: Uri) {
    val resolver = LocalContext.current.contentResolver
    val lock = remember(uri) { Mutex() }
    var count by remember(uri) { mutableStateOf(0) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    var zoom by remember(uri) { mutableStateOf(1f) }
    val list = rememberLazyListState()
    LaunchedEffect(uri) {
        try {
            count = withContext(Dispatchers.IO) {
                val fd = resolver.openFileDescriptor(uri,"r") ?: error("PDF inaccesible")
                val pdf = try { PdfRenderer(fd) } catch(e: Exception) { fd.close(); throw e }
                pdf.use { it.pageCount }
            }
            if(count == 0) error = "PDF vacío"
        } catch(e: kotlinx.coroutines.CancellationException) { throw e }
        catch(e: Exception) { error = e.message ?: "Error de lectura" }
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF343434))) {
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp), verticalAlignment=Alignment.CenterVertically) {
            Text(if(count>0) "${list.firstVisibleItemIndex+1} / $count" else "PDF", modifier=Modifier.weight(1f))
            TextButton(onClick={zoom=(zoom-.25f).coerceAtLeast(1f)}) { Text("−") }
            TextButton(onClick={zoom=1f}) { Text("${(zoom*100).toInt()}%") }
            TextButton(onClick={zoom=(zoom+.25f).coerceAtMost(3f)}) { Text("+") }
        }
        if(error != null) Text(error!!)
        else if(count == 0) CircularProgressIndicator()
        else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val width = maxWidth
            val horizontal = rememberScrollState()
            Box(Modifier.fillMaxSize().horizontalScroll(horizontal)) {
                LazyColumn(state=list, modifier=Modifier.width(width*zoom).fillMaxHeight(), verticalArrangement=Arrangement.spacedBy(8.dp), contentPadding=PaddingValues(vertical=4.dp)) {
                    items(count, key={it}) { index ->
                        var image by remember(uri,index) { mutableStateOf<Bitmap?>(null) }
                        var failure by remember(uri,index) { mutableStateOf<String?>(null) }
                        LaunchedEffect(uri,index) {
                            try {
                                image = lock.withLock {
                                    withContext(Dispatchers.IO) {
                                        val fd=resolver.openFileDescriptor(uri,"r") ?: error("PDF inaccesible")
                                        val pdf=try { PdfRenderer(fd) } catch(e:Exception) { fd.close(); throw e }
                                        pdf.use {
                                            it.openPage(index).use { page ->
                                                val scale=minOf(1600f/maxOf(page.width,page.height),2f)
                                                Bitmap.createBitmap((page.width*scale).toInt().coerceAtLeast(1),(page.height*scale).toInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888).apply {
                                                    eraseColor(android.graphics.Color.WHITE)
                                                    page.render(this,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                                }
                                            }
                                        }
                                    }
                                }
                            } catch(e:kotlinx.coroutines.CancellationException) { throw e }
                            catch(e:Exception) { failure=e.message ?: "Error de página" }
                        }
                        val bitmap=image
                        if(bitmap!=null) Image(bitmap.asImageBitmap(),"Página ${index+1}",Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat()/bitmap.height))
                        else Box(Modifier.fillMaxWidth().aspectRatio(0.707f).background(Color.White),contentAlignment=Alignment.Center) {
                            if(failure!=null) Text(failure!!,color=Color.Black) else CircularProgressIndicator()
                        }
                    }
                }
            }
        }
    }
}
