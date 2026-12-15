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
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

internal fun readSlides(input: InputStream, odp:Boolean): List<String> {
    val result=sortedMapOf<Int,String>()
    var total=0L; var entries=0
    val pattern=Regex("ppt/slides/slide([1-9][0-9]*).xml")
    ZipInputStream(input).use { zip ->
        val buf=ByteArray(8192)
        while(true) {
            val entry=zip.nextEntry ?: break
            require(++entries<=4096)
            val index=if(odp) { if(entry.name=="content.xml") 1 else null } else pattern.matchEntire(entry.name)?.groupValues?.get(1)?.toIntOrNull()
            val out=ByteArrayOutputStream()
            while(true) {
                val n=zip.read(buf); if(n<0) break
                total+=n; require(total<=64L*1024*1024) { "Presentación demasiado grande" }
                if(index!=null) { require(out.size()+n<=8*1024*1024); out.write(buf,0,n) }
            }
            if(index==null) continue
            val factory=SAXParserFactory.newInstance().apply {
                isNamespaceAware=true
                setFeature("http://xml.org/sax/features/external-general-entities",false)
                setFeature("http://xml.org/sax/features/external-parameter-entities",false)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl",true)
            }
            val draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
            val textNs=if(odp) "urn:oasis:names:tc:opendocument:xmlns:text:1.0" else "http://schemas.openxmlformats.org/drawingml/2006/main"
            var inside=false; var capture=0; var page=0; var text=StringBuilder()
            fun append(s:String) { require(text.length+s.length<=100000); text.append(s) }
            fun store(i:Int) { require(result.size<200 && i !in result); result[i]=text.toString(); text=StringBuilder() }
            factory.newSAXParser().parse(out.toByteArray().inputStream(),object:DefaultHandler(){
                override fun startElement(uri:String,localName:String,qName:String,attributes:Attributes) {
                    if(odp && uri==draw && localName=="page") { inside=true; page++ }
                    if(!odp || inside) {
                        if(uri==textNs && (if(odp) localName in listOf("p","h") else localName=="t")) capture++
                    }
                }
                override fun characters(ch:CharArray,start:Int,length:Int) { if(capture>0) append(String(ch,start,length)) }
                override fun endElement(uri:String,localName:String,qName:String) {
                    if(uri==textNs && (if(odp) localName in listOf("p","h") else localName=="t") && capture>0) capture--
                    if(uri==textNs && localName in listOf("p","h") && (!odp || inside)) append("\n")
                    if(odp && uri==draw && localName=="page") { store(page); inside=false; capture=0 }
                }
            })
            if(!odp) store(index)
        }
    }
    require(result.isNotEmpty()) { "No se encontraron diapositivas" }
    return result.values.toList()
}
@Composable internal fun EcoSlidesReader(uri:Uri,zoom:Float,odp:Boolean,pageDark:Boolean=false) {
    val resolver=LocalContext.current.contentResolver
    var slides by remember(uri){mutableStateOf<List<String>?>(null)}
    var error by remember(uri){mutableStateOf<String?>(null)}
    LaunchedEffect(uri) {
        try { slides=withContext(Dispatchers.IO){ (resolver.openInputStream(uri) ?: error("Archivo inaccesible")).use { readSlides(it,odp) } } }
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:Exception){error=e.message ?: "Error de lectura"}
    }
    Text("EcoSlides · Vista de texto por diapositiva")
    Text("No reproduce imágenes, diseño, animaciones ni orden personalizado PPTX.")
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
