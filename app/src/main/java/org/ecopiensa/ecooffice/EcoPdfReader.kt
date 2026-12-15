package org.ecopiensa.ecooffice

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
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
internal fun EcoPdfReader(uri: Uri,pageDark:Boolean=false) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val scope = rememberCoroutineScope()
    var selectable by remember(uri) { mutableStateOf<String?>(null) }
    var note by remember(uri) { mutableStateOf("") }
    var edit by remember(uri) { mutableStateOf(false) }
    var status by remember(uri) { mutableStateOf("") }
    var busy by remember(uri) { mutableStateOf(false) }
    var targetPage by remember(uri) { mutableStateOf(0) }
    var inkOpen by remember(uri){mutableStateOf(false)}
    var drawn by remember(uri){mutableStateOf<Bitmap?>(null)}
    var pagePreview by remember(uri){mutableStateOf<Bitmap?>(null)}
    var stamp by remember(uri) { mutableStateOf<Uri?>(null) }
    var stampX by remember(uri) { mutableStateOf(0.8f) }
    var stampY by remember(uri) { mutableStateOf(0.9f) }
    var stampWidth by remember(uri) { mutableStateOf(0.25f) }
    var stampDialog by remember(uri) { mutableStateOf(false) }
    val pickStamp=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { selected ->
        if(selected!=null) { drawn=null; stamp=selected; stampDialog=true }
    }
    val saveStamp=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { target ->
        val selected=stamp
        val signature=drawn
        if(target!=null && (selected!=null || signature!=null)) {
            val page=targetPage; val x=stampX; val y=stampY; val w=stampWidth
            busy=true
            scope.launch {
                try { withContext(Dispatchers.IO){if(signature!=null) EcoPdfTools.addBitmap(context,uri,target,signature,page,x,y,w) else EcoPdfTools.addImage(context,uri,target,requireNotNull(selected),page,x,y,w)};status="Copia PDF con imagen o firma guardada" }
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){status="Error: "+e.message}
                finally {busy=false}
            }
        }
    }
    val exportWord=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document")) { target ->
        if(target!=null) {
            busy=true
            scope.launch {
                try { withContext(Dispatchers.IO){EcoPdfTools.exportDocx(context,uri,target)}; status="DOCX de texto guardado" }
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){status="Error: "+e.message}
                finally{busy=false}
            }
        }
    }
    val exportText = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { target ->
        if(target != null) {
            busy=true
            scope.launch {
                try { withContext(Dispatchers.IO) { EcoPdfTools.extractText(context,uri,target) }; status="Texto exportado" }
                catch(e:kotlinx.coroutines.CancellationException) { throw e }
                catch(e:Exception) { status="Error: "+e.message }
                finally { busy=false }
            }
        }
    }
    val saveNote = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { target ->
        if(target != null) {
            val text=note
            val page=targetPage
            busy=true
            scope.launch {
                try { withContext(Dispatchers.IO) { EcoPdfTools.addText(context,uri,target,page,text) }; status="Copia PDF guardada" }
                catch(e:kotlinx.coroutines.CancellationException) { throw e }
                catch(e:Exception) { status="Error: "+e.message }
                finally { busy=false }
            }
        }
    }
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
        DocumentZoomBar(zoom, { zoom = it }, if(count>0) "${list.firstVisibleItemIndex+1} / $count" else "PDF")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            TextButton(enabled=!busy && count>0,onClick={
                val page=list.firstVisibleItemIndex
                busy=true
                scope.launch {
                    try { selectable=withContext(Dispatchers.IO){EcoPdfTools.pageText(context,uri,page)} }
                    catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(e:Exception){status=e.message ?: "Error de lectura"}
                    finally {busy=false}
                }
            }) { Text("Seleccionar texto") }
            TextButton(enabled=!busy && count>0,onClick={targetPage=list.firstVisibleItemIndex;inkOpen=true}) { Text("Firmar aquí") }
            TextButton(enabled=!busy && count>0,onClick={targetPage=list.firstVisibleItemIndex;pickStamp.launch(arrayOf("image/*"))}) { Text("Insertar firma / imagen") }
            TextButton(enabled=!busy && count>0,onClick={exportWord.launch("ECOOffice-convertido.docx")}) { Text("PDF a Word (texto)") }
            TextButton(enabled=!busy && count>0,onClick={exportText.launch("ECOOffice-texto.txt")}) { Text("Extraer texto") }
            TextButton(enabled=!busy && count>0,onClick={targetPage=list.firstVisibleItemIndex; note=""; edit=true}) { Text("Agregar texto") }
        }
        if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(status.isNotBlank()) Text(status)
        selectable?.let { text ->
            AlertDialog(onDismissRequest={selectable=null},title={Text("Texto de la página")},text={
                Box(Modifier.heightIn(max=340.dp).verticalScroll(rememberScrollState())) {
                    androidx.compose.foundation.text.selection.SelectionContainer { Text(text.ifBlank{"Sin capa de texto. Requiere OCR."}) }
                }
            },confirmButton={TextButton(onClick={selectable=null}){Text("Cerrar")}})
        }
        if(inkOpen) EcoInkDialog(onInsert={bitmap->drawn=bitmap;stamp=null;stampDialog=true},onClose={inkOpen=false})
        LaunchedEffect(stampDialog,targetPage) {
            pagePreview=null
            if(stampDialog && drawn!=null) try {
                pagePreview=withContext(Dispatchers.IO){
                    val fd=resolver.openFileDescriptor(uri,"r") ?: error("PDF inaccesible")
                    val renderer=try{PdfRenderer(fd)}catch(e:Exception){fd.close();throw e}
                    renderer.use{r->r.openPage(targetPage).use{p->
                        val s=800f/maxOf(p.width,p.height)
                        Bitmap.createBitmap((p.width*s).toInt().coerceAtLeast(1),(p.height*s).toInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888).apply{eraseColor(android.graphics.Color.WHITE);p.render(this,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)}
                    }}
                }
            } catch(e:kotlinx.coroutines.CancellationException){throw e} catch(e:Exception){status=e.message ?: "Vista previa no disponible"}
        }
        if(stampDialog) AlertDialog(onDismissRequest={stampDialog=false},title={Text("Firma o imagen · página ${targetPage+1}")},text={
            Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState())) {
                val page=pagePreview;val signature=drawn
                if(page!=null && signature!=null) {
                    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(page.width.toFloat()/page.height)) {
                        Image(page.asImageBitmap(),"Página de destino",Modifier.fillMaxSize())
                        val b=NativeCore.imagePlacement(page.width.toFloat(),page.height.toFloat(),signature.width.toFloat()/signature.height,stampX,stampY,stampWidth)
                        if(b!=null) {
                            val sw=maxWidth*(b[2]/page.width); val sh=maxHeight*(b[3]/page.height)
                            Image(signature.asImageBitmap(),"Firma manuscrita",Modifier.offset(x=maxWidth*(b[0]/page.width),y=maxHeight*(1f-(b[1]+b[3])/page.height)).size(sw,sh)
                                .pointerInput(page,signature,stampWidth){
                                    detectDragGestures { change,delta->
                                        change.consume()
                                        val freeX=(page.width-b[2]).coerceAtLeast(1f)
                                        val freeY=(page.height-b[3]).coerceAtLeast(1f)
                                        stampX=(stampX+delta.x/size.width.coerceAtLeast(1)*b[2]/freeX).coerceIn(0f,1f)
                                        stampY=(stampY+delta.y/size.height.coerceAtLeast(1)*b[3]/freeY).coerceIn(0f,1f)
                                    }
                                })
                        }
                    }
                }
                Text("Selecciona la posición y tamaño. Se guarda una copia; el original permanece intacto.")
                Text("Horizontal: ${(stampX*100).toInt()} %")
                Slider(value=stampX,onValueChange={stampX=it})
                Text("Vertical: ${(stampY*100).toInt()} %")
                Slider(value=stampY,onValueChange={stampY=it})
                Text("Ancho: ${(stampWidth*100).toInt()} %")
                Slider(value=stampWidth,onValueChange={stampWidth=it},valueRange=0.05f..0.9f)
            }
        },confirmButton={TextButton(onClick={stampDialog=false;saveStamp.launch("ECOOffice-firmado.pdf")}){Text("Guardar copia")}},dismissButton={TextButton(onClick={stampDialog=false}){Text("Cancelar")}})
        if(edit) AlertDialog(onDismissRequest={edit=false},title={Text("Texto en página ${targetPage+1}")},text={
            Column { Text("Se añade al margen inferior de una copia PDF."); OutlinedTextField(value=note,onValueChange={note=it.take(120)},singleLine=true) }
        },confirmButton={TextButton(enabled=note.isNotBlank(),onClick={edit=false; saveNote.launch("ECOOffice-editado.pdf")}) { Text("Guardar copia") }},dismissButton={TextButton(onClick={edit=false}) { Text("Cancelar") }})
        if(error != null) Text(error!!)
        else if(count == 0) CircularProgressIndicator()
        else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val width = maxWidth
            val horizontal = rememberScrollState()
            LaunchedEffect(zoom) { if (zoom == 1f) horizontal.scrollTo(0) }
            Box(Modifier.fillMaxSize().documentGestures { factor, pan ->
                zoom = documentZoom(zoom, factor)
                horizontal.dispatchRawDelta(-pan.x)
                list.dispatchRawDelta(-pan.y)
            }.horizontalScroll(horizontal)) {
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
                        if(bitmap!=null) Image(bitmap.asImageBitmap(),"Página ${index+1}",Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat()/bitmap.height),colorFilter=if(pageDark) androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(floatArrayOf(-1f,0f,0f,0f,255f,0f,-1f,0f,0f,255f,0f,0f,-1f,0f,255f,0f,0f,0f,1f,0f))) else null)
                        else Box(Modifier.fillMaxWidth().aspectRatio(0.707f).background(Color.White),contentAlignment=Alignment.Center) {
                            if(failure!=null) Text(failure!!,color=Color.Black) else CircularProgressIndicator()
                        }
                    }
                }
            }
        }
    }
}
