package org.ecopiensa.ecooffice

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.Alignment
import android.graphics.Bitmap
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable internal fun WordStructureView(doc:WordStructure,zoom:Float,dark:Boolean,signature:Bitmap?=null,signaturePage:Int=0,x:Float=.5f,y:Float=.75f,width:Float=.25f,selected:Boolean=false,onSelect:(Int)->Unit={},onMove:(Float,Float)->Unit={_,_->},onResize:(Float)->Unit={},behind:Boolean=false,onRemove:()->Unit={},onReplace:()->Unit={},onChoosePage:(Int)->Unit={}){
    val pages=remember(doc){paginateWord(doc)}
    Column(verticalArrangement=Arrangement.spacedBy(14.dp)){
    for((pageIndex,page) in pages.withIndex()){
    key(pageIndex){
    val fg=if(dark) Color(0xFFE8EAED) else Color.Black
    val bg=if(dark) Color(0xFF303134) else Color.White
    if(signature!=null){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            androidx.compose.material3.TextButton(onClick={onChoosePage(pageIndex)}){Text("Colocar en página "+(pageIndex+1))}
            if(signaturePage==pageIndex){
                androidx.compose.material3.TextButton(onClick=onRemove){Text("Eliminar")}
                androidx.compose.material3.TextButton(onClick=onReplace){Text("Cambiar")}
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().background(bg)){
        val w=maxWidth
        val h=w*(doc.height.toFloat()/doc.width)
        if(signature!=null && signaturePage==pageIndex && behind && !selected) SignatureOverlay(signature,doc.width.toFloat()/doc.height,x,y,width,onMove,onResize,false){onSelect(pageIndex)}
        val factor=(w.value/(doc.width/20f)).coerceAtLeast(0.1f)
        val fontScale=LocalDensity.current.fontScale
        Column(Modifier.fillMaxWidth().heightIn(min=h).padding(start=w*(doc.margins[0].toFloat()/doc.width).coerceAtMost(.35f),end=w*(doc.margins[2].toFloat()/doc.width).coerceAtMost(.35f),top=w*(doc.margins[1].toFloat()/doc.width).coerceAtMost(.35f),bottom=w*(doc.margins[3].toFloat()/doc.width).coerceAtMost(.35f))){
            @Composable fun paragraphs(items:List<WordParagraph>){
                for(p in items){
                    
                    Spacer(Modifier.height((p.before/20f*factor).dp))
                    val s=buildAnnotatedString {
                        for(r in p.runs) withStyle(SpanStyle(fontSize=((r.halfPoints?:22)/2f*factor/fontScale).sp,fontWeight=if(r.bold) FontWeight.Bold else FontWeight.Normal,fontStyle=if(r.italic) FontStyle.Italic else FontStyle.Normal,color=r.color?.takeIf{it.matches(Regex("[0-9A-Fa-f]{6}"))}?.let{Color(0xFF000000 or it.toLong(16))}?:fg,fontFamily=when(r.font?.lowercase()){ "times new roman","cambria","georgia"->FontFamily.Serif;"courier new","consolas"->FontFamily.Monospace;else->FontFamily.SansSerif})){append(r.text)}
                    }
                    if(s.isNotEmpty()) SelectionContainer{Text(s,color=fg,style=TextStyle(fontSize=(11f*factor/fontScale).sp,lineHeight=((p.runs.maxOfOrNull{it.halfPoints?:22}?:22)/2f*factor*1.2f/fontScale).sp,letterSpacing=0.sp),modifier=Modifier.fillMaxWidth(),textAlign=when(p.align){"center"->TextAlign.Center;"right"->TextAlign.End;"both"->TextAlign.Justify;else->TextAlign.Start})}
                    for((index,path) in p.pictures.withIndex()){
                        val bytes=doc.media[path]
                        var image by remember(bytes){mutableStateOf<android.graphics.Bitmap?>(null)}
                        LaunchedEffect(bytes){if(bytes!=null)image=withContext(Dispatchers.IO){
                            val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                            BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
                            if(opts.outWidth<=0||opts.outHeight<=0)null else {
                                var sample=1
                                while(maxOf(opts.outWidth,opts.outHeight)/sample>1600)sample*=2
                                BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=sample})
                            }
                        }}
                        image?.let{bitmap->
                            val fraction=p.pictureWidths.getOrNull(index)?.let{(it/635f/(doc.width-doc.margins[0]-doc.margins[2]).coerceAtLeast(1)).coerceIn(.02f,1f)}?:1f
                            Image(bitmap.asImageBitmap(),"Imagen del documento",Modifier.align(when(p.align){"center"->Alignment.CenterHorizontally;"right"->Alignment.End;else->Alignment.Start}).fillMaxWidth(fraction).aspectRatio(bitmap.width.toFloat()/bitmap.height))
                        }
                    }
                    Spacer(Modifier.height((p.after/20f*factor).dp))
                }
            }
            paragraphs(doc.header)
            paragraphs(page.paragraphs)
            paragraphs(doc.footer)
            if(doc.footer.isEmpty()) Text("Página "+(pageIndex+1),color=fg,fontSize=(9f*factor/fontScale).sp,modifier=Modifier.align(Alignment.CenterHorizontally))
        }
        if(signature!=null && signaturePage==pageIndex && (!behind||selected)) SignatureOverlay(signature,doc.width.toFloat()/doc.height,x,y,width,onMove,onResize,selected){onSelect(pageIndex)}
    }
    }
    }
    }
}
