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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable internal fun WordStructureView(doc:WordStructure,zoom:Float,dark:Boolean){
    val fg=if(dark) Color(0xFFE8EAED) else Color.Black
    val bg=if(dark) Color(0xFF303134) else Color.White
    BoxWithConstraints(Modifier.fillMaxWidth().background(bg)){
        val w=maxWidth
        val h=w*(doc.height.toFloat()/doc.width)
        val factor=(w.value/595f).coerceAtLeast(0.1f)
        Column(Modifier.fillMaxWidth().heightIn(min=h).padding(start=w*(doc.margins[0].toFloat()/doc.width).coerceAtMost(.35f),end=w*(doc.margins[2].toFloat()/doc.width).coerceAtMost(.35f),top=w*(doc.margins[1].toFloat()/doc.width).coerceAtMost(.35f),bottom=w*(doc.margins[3].toFloat()/doc.width).coerceAtMost(.35f))){
            @Composable fun paragraphs(items:List<WordParagraph>){
                for(p in items){
                    if(p.breakBefore) Spacer(Modifier.height(24.dp))
                    val s=buildAnnotatedString {
                        for(r in p.runs) withStyle(SpanStyle(fontSize=((r.halfPoints?:22)/2f*factor).sp,fontWeight=if(r.bold) FontWeight.Bold else FontWeight.Normal,fontStyle=if(r.italic) FontStyle.Italic else FontStyle.Normal)){append(r.text)}
                    }
                    if(s.isNotEmpty()) SelectionContainer{Text(s,color=fg,modifier=Modifier.fillMaxWidth(),textAlign=when(p.align){"center"->TextAlign.Center;"right"->TextAlign.End;"both"->TextAlign.Justify;else->TextAlign.Start})}
                    for(path in p.pictures){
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
                        image?.let{Image(it.asImageBitmap(),"Imagen del documento",Modifier.fillMaxWidth().aspectRatio(it.width.toFloat()/it.height))}
                    }
                    Spacer(Modifier.height(3.dp))
                }
            }
            paragraphs(doc.header)
            paragraphs(doc.body)
            paragraphs(doc.footer)
        }
    }
}
