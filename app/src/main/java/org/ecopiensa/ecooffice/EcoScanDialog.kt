package org.ecopiensa.ecooffice

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.FileProvider
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable internal fun EcoScanDialog(onClose:()->Unit){
    val context=LocalContext.current
    val resolver=context.contentResolver
    val scope=rememberCoroutineScope()
    var source by remember {mutableStateOf<Uri?>(null)}
    var original by remember {mutableStateOf<Bitmap?>(null)}
    var preview by remember {mutableStateOf<Bitmap?>(null)}
    var busy by remember {mutableStateOf(false)}
    var status by remember {mutableStateOf("")}
    val pages=remember{mutableStateListOf<Bitmap>()}
    var crop by remember{mutableStateOf(false)}
    var left by remember{mutableStateOf(0f)}
    var right by remember{mutableStateOf(0f)}
    var top by remember{mutableStateOf(0f)}
    var bottom by remember{mutableStateOf(0f)}
    var searchable by remember{mutableStateOf(false)}
    var language by remember{mutableStateOf("spa+eng")}
    var recognized by remember{mutableStateOf<String?>(null)}
    val pdfSave=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")){target->
        if(target!=null && pages.isNotEmpty()){
            val snapshot=pages.toList()
            val useOcr=searchable;val lang=language
            busy=true;status="Preparando PDF…"
            var words=0
            scope.launch{
                try{withContext(Dispatchers.IO){
                    require(target!=source){"El destino no puede ser el archivo original"}
                    (resolver.openOutputStream(target,"wt")?:error("Destino inaccesible")).use{out->
                        if(useOcr)words=EcoSearchablePdf.write(context,snapshot,lang,out) else EcoScanPdf.write(snapshot,out)
                    }
                };status="PDF de "+snapshot.size+" páginas guardado"+(if(useOcr) " · "+words+" palabras OCR incorporadas" else "")}
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){status=e.message?:"Error exportando PDF"}
                finally{busy=false}
            }
        }
    }
    var capturePath by rememberSaveable{mutableStateOf<String?>(null)}
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()){ok->
        val file=capturePath?.let{File(it)}
        capturePath=null
        if(file!=null){
            if(!ok){file.delete();status="Captura cancelada"}
            else{
                busy=true
                scope.launch{
                    try{
                        val bitmap=withContext(Dispatchers.IO){EcoCapture.decode(file)}
                        source=null;original=bitmap;preview=bitmap;recognized=null
                        status="Captura: "+bitmap.width+" × "+bitmap.height+" píxeles procesados"
                    }catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(e:Exception){status=e.message?:"Error de captura"}
                    finally{file.delete();busy=false}
                }
            }
        }
    }
    val textSave=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")){target->
        if(target!=null && recognized!=null){
            val text=recognized.orEmpty()
            scope.launch{
                try{withContext(Dispatchers.IO){(resolver.openOutputStream(target,"wt")?:error("Destino inaccesible")).use{it.write(text.toByteArray(Charsets.UTF_8))}};status="Texto OCR guardado"}
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){status=e.message?:"Error guardando texto"}
            }
        }
    }
    val wordSave=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document")){target->
        if(target!=null && recognized!=null){
            val text=recognized.orEmpty()
            scope.launch{
                try{withContext(Dispatchers.IO){(resolver.openOutputStream(target,"wt")?:error("Destino inaccesible")).use{EcoDocxWriter.write(text,it)}};status="Texto OCR exportado a DOCX"}
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){status=e.message?:"Error exportando Word"}
            }
        }
    }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){
            busy=true;status=""
            scope.launch{
                try{
                    val decoded=withContext(Dispatchers.IO){
                        val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                        (resolver.openInputStream(uri)?:error("Imagen inaccesible")).use{BitmapFactory.decodeStream(it,null,opts)}
                        require(opts.outWidth>0&&opts.outHeight>0)
                        var sample=1
                        while(maxOf(opts.outWidth,opts.outHeight)/sample>1800)sample*=2
                        (resolver.openInputStream(uri)?:error("Imagen inaccesible")).use{
                            BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})
                        }?:error("Imagen inválida")
                    }
                    source=uri;original=decoded;preview=decoded;recognized=null
                }catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){status=e.message?:"Error de lectura"}
                finally{busy=false}
            }
        }
    }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){target->
        val bitmap=preview
        if(target!=null&&bitmap!=null){
            busy=true
            scope.launch{
                try{withContext(Dispatchers.IO){require(target!=source);(resolver.openOutputStream(target,"wt")?:error("Destino inaccesible")).use{check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}};status="Copia PNG guardada"}
                catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){status=e.message?:"Error de guardado"}
                finally{busy=false}
            }
        }
    }
    fun process(binary:Boolean){
        val bitmap=preview?:return
        busy=true;status="";recognized=null
        scope.launch{
            try{
                preview=withContext(Dispatchers.Default){
                    val w=bitmap.width;val h=bitmap.height
                    require(w.toLong()*h<=4_000_000L)
                    val p=IntArray(w*h);bitmap.getPixels(p,0,w,0,0,w,h)
                    val result=NativeCore.scanPixels(p,w,h,binary)?:error("Motor Rust no disponible")
                    Bitmap.createBitmap(result,w,h,Bitmap.Config.ARGB_8888)
                }
            }catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){status=e.message?:"Error de procesamiento"}
            finally{busy=false}
        }
    }
    if(crop && preview!=null){
        val bitmap=preview!!
        val rect=scanCrop(bitmap.width,bitmap.height,left,top,right,bottom)
        AlertDialog(onDismissRequest={crop=false},title={Text("Recortar documento")},text={
            Column(Modifier.heightIn(max=460.dp).verticalScroll(rememberScrollState())){
                val sample=remember(bitmap,rect){Bitmap.createBitmap(bitmap,rect.x,rect.y,rect.width,rect.height)}
                Image(sample.asImageBitmap(),"Vista del recorte",Modifier.fillMaxWidth().heightIn(max=180.dp))
                Text("Izquierda");Slider(value=left,onValueChange={left=it},valueRange=0f..0.4f)
                Text("Derecha");Slider(value=right,onValueChange={right=it},valueRange=0f..0.4f)
                Text("Superior");Slider(value=top,onValueChange={top=it},valueRange=0f..0.4f)
                Text("Inferior");Slider(value=bottom,onValueChange={bottom=it},valueRange=0f..0.4f)
            }
        },confirmButton={TextButton(onClick={
            preview=Bitmap.createBitmap(bitmap,rect.x,rect.y,rect.width,rect.height)
            recognized=null;crop=false
        }){Text("Aplicar recorte")}},dismissButton={TextButton(onClick={crop=false}){Text("Cancelar")}})
    }
    AlertDialog(onDismissRequest={if(!busy)onClose()},title={Text("EcoScanner · OCR local")},text={
        Column(Modifier.heightIn(max=460.dp).verticalScroll(rememberScrollState())){
            Text("Procesamiento Rust y OCR Tesseract sin enviar documentos a Internet.")
            OutlinedButton(enabled=!busy,onClick={try{
                val dir=File(context.cacheDir,"scan-capture").apply{mkdirs()}
                dir.listFiles()?.filter{it.isFile&&System.currentTimeMillis()-it.lastModified()>86400000L}?.forEach{it.delete()}
                val file=File.createTempFile("capture-", ".jpg",dir)
                capturePath=file.absolutePath
                camera.launch(FileProvider.getUriForFile(context,context.packageName+".scan",file))
            }catch(e:Exception){capturePath?.let{File(it).delete()};capturePath=null;status=e.message?:"Cámara no disponible"}}){Text("Tomar fotografía")}
            OutlinedButton(enabled=!busy,onClick={pick.launch(arrayOf("image/*"))}){Text("Importar fotografía")}
            preview?.let{Image(it.asImageBitmap(),"Vista previa del documento",Modifier.fillMaxWidth().heightIn(max=240.dp))}
            if(original!=null){
                OutlinedButton(enabled=!busy,onClick={process(false)}){Text("Grises y contraste")}
                OutlinedButton(enabled=!busy,onClick={process(true)}){Text("Blanco y negro")}
                TextButton(enabled=!busy,onClick={preview=original;recognized=null}){Text("Restaurar original")}
            }
            preview?.let{bitmap->
                OutlinedButton(enabled=!busy,onClick={crop=true;left=0f;right=0f;top=0f;bottom=0f}){Text("Recortar bordes")}
                OutlinedButton(enabled=!busy,onClick={
                    val matrix=android.graphics.Matrix().apply{postRotate(90f)}
                    val rotated=Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,matrix,true)
                    original=rotated;preview=rotated;recognized=null
                }){Text("Girar 90°")}
                Row{
                    for((label,code) in listOf("ES" to "spa","EN" to "eng","ES+EN" to "spa+eng")){
                        FilterChip(selected=language==code,onClick={language=code},label={Text(label)},enabled=!busy)
                    }
                }
                Button(enabled=!busy,onClick={
                    busy=true;status="Reconociendo texto…"
                    scope.launch{
                        try{recognized=withContext(Dispatchers.IO){EcoOcr.recognize(context,bitmap,language)};status="OCR terminado. Revisa el texto antes de guardar."}
                        catch(e:kotlinx.coroutines.CancellationException){throw e}
                        catch(e:Exception){status=e.message?:"Error OCR"}
                        finally{busy=false}
                    }
                }){Text("Reconocer texto")}
            }
            preview?.let{bitmap->
                OutlinedButton(enabled=!busy&&pages.size<20,onClick={
                    // Bound memory by preserving a reduced, independent page snapshot.
                    val scale=minOf(1f,1200f/maxOf(bitmap.width,bitmap.height))
                    val w=(bitmap.width*scale).toInt().coerceAtLeast(1)
                    val h=(bitmap.height*scale).toInt().coerceAtLeast(1)
                    val scaled=Bitmap.createScaledBitmap(bitmap,w,h,true)
                    pages.add(scaled.copy(Bitmap.Config.ARGB_8888,false))
                    status="Página "+pages.size+" añadida. Importa o captura la siguiente."
                }){Text("Añadir página al PDF")}
            }
            if(pages.isNotEmpty()){
                Text("Escaneo multipágina · "+pages.size+"/20")
                pages.forEachIndexed{index,page->
                    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                        Image(page.asImageBitmap(),"Página "+(index+1),Modifier.size(56.dp,72.dp))
                        Text("Página "+(index+1),modifier=Modifier.weight(1f))
                        TextButton(enabled=!busy&&index>0,onClick={val previous=pages[index-1];pages[index-1]=pages[index];pages[index]=previous}){Text("↑")}
                        TextButton(enabled=!busy,onClick={pages.removeAt(index)}){Text("Quitar")}
                    }
                }
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
                    Checkbox(checked=searchable,onCheckedChange={searchable=it},enabled=!busy)
                    Text("PDF buscable (OCR local)")
                }
                Button(enabled=!busy,onClick={pdfSave.launch(if(searchable)"ECOOffice-OCR.pdf" else "ECOOffice-escaneo.pdf")}){Text("Guardar PDF multipágina")}
                Text(if(searchable)"Conserva la imagen y añade palabras invisibles. Verifica el reconocimiento antes de usarlo." else "PDF de imágenes sin texto seleccionable.")
            }
            if(recognized!=null){
                OutlinedTextField(value=recognized.orEmpty(),onValueChange={recognized=it.take(500000)},modifier=Modifier.fillMaxWidth().height(160.dp),label={Text("Texto reconocido editable")})
                OutlinedButton(enabled=!busy,onClick={textSave.launch("ECOOffice-OCR.txt")}){Text("Guardar texto")}
                OutlinedButton(enabled=!busy,onClick={wordSave.launch("ECOOffice-OCR.docx")}){Text("Exportar a Word")}
            }
            if(busy)LinearProgressIndicator()
            if(status.isNotBlank())Text(status)
        }
    },confirmButton={TextButton(enabled=!busy&&preview!=null,onClick={save.launch("ECOOffice-escaneo.png")}){Text("Guardar PNG")}},dismissButton={TextButton(enabled=!busy,onClick=onClose){Text("Cerrar")}})
}
