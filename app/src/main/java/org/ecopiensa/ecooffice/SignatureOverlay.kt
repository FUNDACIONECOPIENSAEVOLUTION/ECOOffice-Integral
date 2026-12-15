package org.ecopiensa.ecooffice
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity

@Composable internal fun BoxWithConstraintsScope.SignatureOverlay(bitmap:Bitmap,pageAspect:Float,x:Float,y:Float,width:Float,onMove:(Float,Float)->Unit,onResize:(Float)->Unit,selected:Boolean=true,onSelect:()->Unit={}){
    val density=LocalDensity.current
    val pw=maxWidth;val ph=pw/pageAspect
    val aspect=bitmap.width.toFloat()/bitmap.height
    val w=minOf(pw*width,ph*.9f*aspect);val h=w/aspect
    val freeX=with(density){(pw-w).toPx()}.coerceAtLeast(1f)
    val freeY=with(density){(ph-h).toPx()}.coerceAtLeast(1f)
    val pagePx=with(density){pw.toPx()}.coerceAtLeast(1f)
    val move by rememberUpdatedState(onMove);val resize by rememberUpdatedState(onResize);val select by rememberUpdatedState(onSelect)
    val currentX by rememberUpdatedState(x);val currentY by rememberUpdatedState(y);val currentW by rememberUpdatedState(width)
    val dx by rememberUpdatedState(freeX);val dy by rememberUpdatedState(freeY)
    val dragModifier=if(selected) Modifier.border(1.dp,Color(0xFF1976D2)).pointerInput(bitmap){
        var px=0f;var py=0f
        detectDragGestures(onDragStart={px=currentX;py=currentY}){change,delta->change.consume();px=(px+delta.x/dx).coerceIn(0f,1f);py=(py+delta.y/dy).coerceIn(0f,1f);move(px,py)}
    } else Modifier.pointerInput(bitmap){detectTapGestures(onDoubleTap={select()},onTap={select()})}
    Box(Modifier.offset(x=(pw-w)*x,y=(ph-h)*y).size(w,h).then(dragModifier)){
        Image(bitmap.asImageBitmap(),"Firma",Modifier.fillMaxSize())
        if(selected) for(corner in listOf(Alignment.TopStart,Alignment.TopEnd,Alignment.BottomStart,Alignment.BottomEnd)){
            val direction=if(corner==Alignment.TopStart||corner==Alignment.BottomStart)-1 else 1
            Box(Modifier.align(corner).size(20.dp).pointerInput(bitmap,corner,pagePx){var size=0f;detectDragGestures(onDragStart={size=currentW}){change,delta->change.consume();size=(size+direction*delta.x/pagePx).coerceIn(.05f,.9f);resize(size)}},contentAlignment=Alignment.Center){
                Box(Modifier.size(9.dp).background(Color.White,CircleShape).border(2.dp,Color(0xFF1976D2),CircleShape))
            }
        }
    }
}
