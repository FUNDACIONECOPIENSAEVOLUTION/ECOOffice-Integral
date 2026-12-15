package org.ecopiensa.ecooffice

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class InkStroke(val points: List<Offset>, val color: Color, val width: Float)

private fun renderInk(snapshot:List<InkStroke>,aspect:Float):Bitmap {
                        val points = snapshot.flatMap { s -> s.points.flatMap { listOf(it.x,it.y) } }.toFloatArray()
                        val b = NativeCore.inkBoundsSafe(points) ?: error("Motor Rust no disponible o trazos inválidos")
                        val w=1200f
                        val h=w/aspect.coerceIn(0.5f,5f)
                        val bitmap=Bitmap.createBitmap((b[2]*w).toInt().coerceAtLeast(1),(b[3]*h).toInt().coerceAtLeast(1),Bitmap.Config.ARGB_8888)
                        try {
                            val c=android.graphics.Canvas(bitmap)
                            c.translate(-b[0]*w,-b[1]*h)
                            for (s in snapshot) {
                                val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    this.color=s.color.toArgb(); strokeWidth=s.width*w; strokeCap=Paint.Cap.ROUND; strokeJoin=Paint.Join.ROUND
                                }
                                val p=s.points
                                if(p.size==1) c.drawCircle(p[0].x*w,p[0].y*h,paint.strokeWidth/2,paint)
                                else {
                                    val path=android.graphics.Path().apply {
                                        moveTo(p.first().x*w,p.first().y*h)
                                        for(i in 1 until p.size){val a=p[i-1];val z=p[i];quadTo(a.x*w,a.y*h,(a.x+z.x)*w/2,(a.y+z.y)*h/2)}
                                        lineTo(p.last().x*w,p.last().y*h)
                                    }
                                    paint.style=Paint.Style.STROKE
                                    c.drawPath(path,paint)
                                }
                            }
                            return bitmap
                        } catch(e:Exception) {bitmap.recycle();throw e}
}

// A separate drawing surface avoids consuming document navigation gestures.
@Composable
internal fun EcoInkDialog(onInsert: ((Bitmap) -> Unit)? = null, onClose: () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val strokes = remember { mutableStateListOf<InkStroke>() }
    val redo = remember { mutableStateListOf<InkStroke>() }
    val active = remember { mutableStateListOf<Offset>() }
    var color by remember { mutableStateOf(Color(0xFF173D90)) }
    var width by remember { mutableStateOf(0.006f) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var ratio by remember { mutableStateOf(2f) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { target ->
        if (target != null) {
            val snapshot = strokes.toList()
            val aspect = ratio
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val bitmap=renderInk(snapshot,aspect)
                        try {
                            val out=resolver.openOutputStream(target,"wt") ?: error("Destino inaccesible")
                            out.use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
                        } finally { bitmap.recycle() }
                    }
                    status="Firma PNG transparente guardada"
                } catch(e:kotlinx.coroutines.CancellationException) { throw e }
                catch(e:Exception) { status=e.message ?: "No se pudo guardar" }
                finally { busy=false }
            }
        }
    }
    AlertDialog(
        onDismissRequest={ if(!busy) onClose() },
        title={ Text("EcoInk · Firma y dibujo") },
        text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(if(onInsert!=null) "Dibuja con el dedo y pulsa Colocar en documento." else "Dibuja con el dedo y guarda una imagen transparente.")
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("Azul" to Color(0xFF173D90),"Negro" to Color.Black,"Rojo" to Color(0xFFB91C1C)).forEach { (name,c) ->
                        TextButton(enabled=!busy,onClick={color=c}) { Text(if(color==c) "$name ✓" else name) }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("Fino" to .003f,"Medio" to .006f,"Grueso" to .012f).forEach { (name,w) ->
                        TextButton(enabled=!busy,onClick={width=w}) { Text(if(width==w) "$name ✓" else name) }
                    }
                }
                Canvas(Modifier.fillMaxWidth().height(150.dp).background(Color.White)
                    .semantics { contentDescription="Área de firma manuscrita" }
                    .pointerInput(color,width,busy) {
                        if(busy) return@pointerInput
                        awaitEachGesture {
                            val down=awaitFirstDown()
                            if(size.width<=0 || size.height<=0 || strokes.size>=100 || strokes.sumOf { it.points.size }>=18000) return@awaitEachGesture
                            ratio=size.width.toFloat()/size.height
                            fun norm(p:Offset)=Offset((p.x/size.width).coerceIn(0f,1f),(p.y/size.height).coerceIn(0f,1f))
                            active.clear(); active.add(norm(down.position)); down.consume()
                            try {
                                do {
                                    val event=awaitPointerEvent()
                                    val change=event.changes.firstOrNull { it.id==down.id } ?: break
                                    if(active.size<1500 && change.position != change.previousPosition) active.add(norm(change.position))
                                    change.consume()
                                } while(change.pressed)
                                strokes.add(InkStroke(active.toList(),color,width)); redo.clear()
                            } finally { active.clear() }
                        }
                    }) {
                    fun render(s:InkStroke) {
                        fun pos(p:Offset)=Offset(p.x*size.width,p.y*size.height)
                        if(s.points.size==1) drawCircle(s.color,s.width*size.width/2,pos(s.points[0]))
                        else {
                            val p=s.points
                            val path=androidx.compose.ui.graphics.Path().apply {
                                val first=pos(p.first());moveTo(first.x,first.y)
                                for(i in 1 until p.size){val a=pos(p[i-1]);val z=pos(p[i]);quadraticTo(a.x,a.y,(a.x+z.x)/2,(a.y+z.y)/2)}
                                val last=pos(p.last());lineTo(last.x,last.y)
                            }
                            drawPath(path,s.color,style=androidx.compose.ui.graphics.drawscope.Stroke(width=s.width*size.width,cap=StrokeCap.Round,join=androidx.compose.ui.graphics.StrokeJoin.Round))
                        }
                    }
                    strokes.forEach { render(it) }
                    if(active.isNotEmpty()) render(InkStroke(active.toList(),color,width))
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(enabled=!busy && strokes.isNotEmpty(),onClick={redo.add(strokes.removeAt(strokes.lastIndex))}) {Text("Deshacer")}
                    TextButton(enabled=!busy && redo.isNotEmpty(),onClick={strokes.add(redo.removeAt(redo.lastIndex))}) {Text("Rehacer")}
                    TextButton(enabled=!busy && strokes.isNotEmpty(),onClick={strokes.clear();redo.clear()}) {Text("Limpiar")}
                }
                if(busy) LinearProgressIndicator()
                if(status.isNotBlank()) Text(status)
            }
        },
        confirmButton={TextButton(enabled=!busy && strokes.isNotEmpty(),onClick={if(onInsert==null) save.launch("ECOOffice-firma.png") else { val snapshot=strokes.toList(); val aspect=ratio; busy=true; scope.launch { try { val bitmap=withContext(Dispatchers.Default){renderInk(snapshot,aspect)}; onInsert(bitmap); onClose() } catch(e:kotlinx.coroutines.CancellationException){throw e} catch(e:Exception){status=e.message ?: "Error de firma"} finally{busy=false} } }}) {Text(if(onInsert==null) "Guardar PNG" else "Colocar en documento")}},
        dismissButton={TextButton(enabled=!busy,onClick=onClose) {Text("Cerrar")}}
    )
}
