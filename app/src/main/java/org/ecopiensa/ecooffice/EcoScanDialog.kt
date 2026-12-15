package org.ecopiensa.ecooffice

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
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
    val resolver=LocalContext.current.contentResolver
    val scope=rememberCoroutineScope()
    var source by remember {mutableStateOf<Uri?>(null)}
    var original by remember {mutableStateOf<Bitmap?>(null)}
    var preview by remember {mutableStateOf<Bitmap?>(null)}
    var busy by remember {mutableStateOf(false)}
    var status by remember {mutableStateOf("")}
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
                    source=uri;original=decoded;preview=decoded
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
        val bitmap=original?:return
        busy=true;status=""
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
    AlertDialog(onDismissRequest={if(!busy)onClose()},title={Text("EcoScanner · Preparar imagen")},text={
        Column(Modifier.heightIn(max=460.dp).verticalScroll(rememberScrollState())){
            Text("Importa una fotografía y mejora el contraste localmente con Rust. OCR y captura directa aún pendientes.")
            OutlinedButton(enabled=!busy,onClick={pick.launch(arrayOf("image/*"))}){Text("Importar fotografía")}
            preview?.let{Image(it.asImageBitmap(),"Vista previa del documento",Modifier.fillMaxWidth().heightIn(max=240.dp))}
            if(original!=null){
                OutlinedButton(enabled=!busy,onClick={process(false)}){Text("Grises y contraste")}
                OutlinedButton(enabled=!busy,onClick={process(true)}){Text("Blanco y negro")}
                TextButton(enabled=!busy,onClick={preview=original}){Text("Restaurar original")}
            }
            if(busy)LinearProgressIndicator()
            if(status.isNotBlank())Text(status)
        }
    },confirmButton={TextButton(enabled=!busy&&preview!=null,onClick={save.launch("ECOOffice-escaneo.png")}){Text("Guardar PNG")}},dismissButton={TextButton(enabled=!busy,onClick=onClose){Text("Cerrar")}})
}
