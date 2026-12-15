package org.ecopiensa.ecooffice

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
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
    val context=LocalContext.current
    val resolver = context.contentResolver
    val scope=rememberCoroutineScope()
    var originalText by remember(uri){mutableStateOf<String?>(null)}
    var draft by remember(uri){mutableStateOf<String?>(null)}
    var editing by remember(uri){mutableStateOf(false)}
    var saving by remember(uri){mutableStateOf(false)}
    var status by remember(uri){mutableStateOf("")}
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document")) { target ->
        val text=draft
        if(target!=null && text!=null) {
            saving=true
            scope.launch {
                try { withContext(Dispatchers.IO){require(target!=uri); (resolver.openOutputStream(target,"wt") ?: error("Destino inaccesible")).use { EcoDocxWriter.write(text,it) }};status="Copia DOCX guardada";editing=false }
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){status=e.message ?: "Error guardando"}
                finally{saving=false}
            }
        }
    }
    var structure by remember(uri){mutableStateOf<WordStructure?>(null)}
    var inlineEdit by remember(uri){mutableStateOf(false)}
    val changes=remember(uri){mutableStateMapOf<Int,String>()}
    val saveInline=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document")){target->
        if(target!=null&&changes.isNotEmpty()){
            val snapshot=changes.toMap();saving=true
            scope.launch{
                try{withContext(Dispatchers.IO){
                    require(target!=uri)
                    val bytes=ByteArrayOutputStream()
                    (resolver.openInputStream(uri)?:error("Sin acceso")).use{DocxInlineEdit.write(it,bytes,snapshot)}
                    (resolver.openOutputStream(target,"wt")?:error("Destino inaccesible")).use{bytes.writeTo(it)}
                };status="Copia editada con formato original guardada";inlineEdit=false}
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){status=e.message?:"Error de edición"}
                finally{saving=false}
            }
        }
    }
    var signature by remember(uri){mutableStateOf<android.graphics.Bitmap?>(null)}
    var signDialog by remember(uri){mutableStateOf(false)}
    var place by remember(uri){mutableStateOf(false)}
    var signaturePage by remember(uri){mutableStateOf(0)}
    var sx by remember(uri){mutableStateOf(.5f)}
    var sy by remember(uri){mutableStateOf(.75f)}
    var sw by remember(uri){mutableStateOf(.25f)}
    var behind by remember(uri){mutableStateOf(false)}
    fun removeSignature(){
        signature=null;place=false
        runCatching{WordSignatureDraft.clear(context,uri)}
        status="Firma pendiente eliminada"
    }
    LaunchedEffect(uri){
        try{
            val restored=withContext(Dispatchers.IO){WordSignatureDraft.load(context,uri)}
            if(restored!=null && signature==null){
                signature=restored.bitmap;signaturePage=restored.page;sx=restored.x;sy=restored.y;sw=restored.width;behind=restored.behind;place=true
                status="Borrador local de firma recuperado"
            }
        }catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:Exception){status="No se pudo recuperar borrador de firma"}
    }
    val saveSignature=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document")){target->
        val bitmap=signature;val doc=structure
        if(target!=null && bitmap!=null && doc!=null){
            val x=sx;val y=sy;val width=sw;val back=behind;val anchor=paginateWord(doc).getOrNull(signaturePage)?.firstParagraph?:0
            saving=true
            scope.launch{
                try{withContext(Dispatchers.IO){
                    require(target!=uri)
                    val png=ByteArrayOutputStream().apply{check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,this))}.toByteArray()
                    val temp=ByteArrayOutputStream()
                    (resolver.openInputStream(uri)?:error("Sin acceso")).use{DocxSignature.write(it,temp,png,x,y,width,bitmap.width.toFloat()/bitmap.height,doc.width,doc.height,back,anchor)}
                    (resolver.openOutputStream(target,"wt")?:error("Destino inaccesible")).use{temp.writeTo(it)}
                };status="Copia DOCX con firma guardada";place=false}
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){status=e.message?:"Error de firma"}
                finally{saving=false}
            }
        }
    }
    var layoutError by remember(uri){mutableStateOf<String?>(null)}
    var value by remember(uri) { mutableStateOf<List<String>?>(null) }
    var failure by remember(uri) { mutableStateOf<String?>(null) }
    LaunchedEffect(uri) {
        try {
            val text = withContext(Dispatchers.IO) {
                val input = resolver.openInputStream(uri) ?: throw IllegalStateException("Sin acceso al documento")
                input.use { if (odt) readOdtText(it) else readDocxText(it) }
            }
            originalText=text
            value=withContext(Dispatchers.Default){text.split(Regex("\\n(?=\\S)")).chunked(36).map{it.joinToString("\n")}}
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { failure = e.message ?: "Error de lectura" }
    }
    LaunchedEffect(uri,odt) { if(!odt) try { structure=withContext(Dispatchers.IO){(resolver.openInputStream(uri) ?: error("Sin acceso")).use{readWordStructure(it)}} } catch(e:kotlinx.coroutines.CancellationException){throw e} catch(e:Exception){layoutError=e.message ?: "Formato no disponible"} }
    Text(if (odt) "EcoWord · Vista de texto ODT" else "EcoWord · Vista estructurada DOCX")
    Text(if(!odt && structure!=null) "Vista estructurada preliminar: imágenes y estilos básicos. No equivale a impresión fiel." else "Vista de texto de respaldo, paginación aproximada.")
    if(!odt && structure!=null) OutlinedButton(enabled=!saving&&!inlineEdit&&changes.isEmpty(),onClick={signDialog=true}){Text("Firmar documento Word")}
    if(signDialog) EcoInkDialog(onInsert={signature=it;place=true},onClose={signDialog=false})
    if(signature!=null && structure!=null){
        val pages=remember(structure){paginateWord(structure!!)}
        LaunchedEffect(pages.size){signaturePage=signaturePage.coerceIn(0,pages.lastIndex)}
        Text("Firma pendiente · Página "+(signaturePage+1)+" de "+pages.size)
        Row(verticalAlignment=Alignment.CenterVertically){
            TextButton(enabled=signaturePage>0,onClick={signaturePage--;place=true}){Text("Anterior")}
            TextButton(enabled=signaturePage<pages.lastIndex,onClick={signaturePage++;place=true}){Text("Siguiente")}
        }
        if(place){
            Text("Arrastra la firma sobre la hoja o ajusta su posición.")
            Text("Horizontal");Slider(value=sx,onValueChange={sx=it})
            Text("Vertical");Slider(value=sy,onValueChange={sy=it})
            Text("Tamaño");Slider(value=sw,onValueChange={sw=it},valueRange=.05f..0.9f)
            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(checked=behind,onCheckedChange={behind=it});Text("Detrás del texto")}
            TextButton(onClick={place=false}){Text("Aceptar posición")}
        }else Text("Toca dos veces la firma para volver a moverla.")
        OutlinedButton(enabled=!saving,onClick={
            val bitmap=signature?:return@OutlinedButton
            val draft=WordSignatureDraft.Draft(bitmap,signaturePage,sx,sy,sw,behind)
            scope.launch{
                try{withContext(Dispatchers.IO){WordSignatureDraft.save(context,uri,draft)};status="Borrador privado guardado en este dispositivo"}
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){status=e.message?:"Error guardando borrador"}
            }
        }){Text("Conservar borrador de firma")}
        Row{
            TextButton(enabled=!saving,onClick={removeSignature()}){Text("Eliminar firma")}
            TextButton(enabled=!saving,onClick={signDialog=true}){Text("Cambiar firma")}
            TextButton(enabled=!saving,onClick={saveSignature.launch("ECOOffice-firmado.docx")}){Text("Guardar copia")}
        }
    }
    if(layoutError!=null) Text("Vista estructurada no disponible: "+layoutError)
    if(!odt&&structure!=null){
        OutlinedButton(enabled=!saving&&signature==null,onClick={inlineEdit=!inlineEdit}){Text(if(inlineEdit)"Terminar edición sobre hoja" else "Editar sobre la hoja (básico)")}
        if(inlineEdit)Text("Toca un párrafo de estilo uniforme. Campos, tablas complejas y estilos mixtos están protegidos.")
        if(changes.isNotEmpty()){
            TextButton(enabled=!saving,onClick={saveInline.launch("ECOOffice-editado.docx")}){Text("Guardar copia conservando formato")}
            TextButton(enabled=!saving,onClick={changes.clear();inlineEdit=false}){Text("Descartar cambios")}
        }
    }
    if(originalText!=null&&(odt||structure==null)) OutlinedButton(onClick={if(draft==null)draft=originalText;editing=true}) {Text("Editar texto y guardar copia DOCX")}
    if(status.isNotBlank()) Text(status)
    if(editing) AlertDialog(onDismissRequest={if(!saving) editing=false},title={Text("Editar copia de texto")},text={Column {
        Text("La copia no conserva estilos, imágenes ni tablas del original.")
        OutlinedTextField(value=draft.orEmpty(),onValueChange={draft=it.take(500000)},modifier=Modifier.fillMaxWidth().height(250.dp),enabled=!saving)
        if(saving) LinearProgressIndicator()
    }},confirmButton={TextButton(enabled=!saving,onClick={save.launch("ECOOffice-editado.docx")}){Text("Guardar DOCX")}},dismissButton={TextButton(enabled=!saving,onClick={editing=false}){Text("Volver")}})
    if(!odt && structure!=null) WordStructureView(structure!!,zoom,pageDark,signature,signaturePage,sx,sy,sw,place,{place=true},{x,y->sx=x;sy=y},{sw=it},behind,{removeSignature()},{signDialog=true},{signaturePage=it;place=true},inlineEdit,changes,{index,text->changes[index]=text})
    else if (failure != null) Text("No se pudo abrir: " + failure)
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
