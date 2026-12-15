package org.ecopiensa.ecooffice
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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

@Composable internal fun BoxWithConstraintsScope.SignatureOverlay(bitmap:Bitmap,pageAspect:Float,x:Float,y:Float,width:Float,onMove:(Float,Float)->Unit,onResize:(Float)->Unit){
    val density=LocalDensity.current
    val pw=maxWidth;val ph=pw/pageAspect
    val aspect=bitmap.width.toFloat()/bitmap.height
    val w=minOf(pw*width,ph*.9f*aspect);val h=w/aspect
    val freeX=with(density){(pw-w).toPx()}.coerceAtLeast(1f)
    val freeY=with(density){(ph-h).toPx()}.coerceAtLeast(1f)
    val pagePx=with(density){pw.toPx()}.coerceAtLeast(1f)
    val move by rememberUpdatedState(onMove);val resize by rememberUpdatedState(onResize)
    val currentX by rememberUpdatedState(x);val currentY by rememberUpdatedState(y);val currentW by rememberUpdatedState(width)
    val dx by rememberUpdatedState(freeX);val dy by rememberUpdatedState(freeY)
    Box(Modifier.offset(x=(pw-w)*x,y=(ph-h)*y).size(w,h).border(1.dp,Color(0xFF1976D2)).pointerInput(bitmap){
        detectDragGestures{change,delta->change.consume();move((currentX+delta.x/dx).coerceIn(0f,1f),(currentY+delta.y/dy).coerceIn(0f,1f))}
    }){
        Image(bitmap.asImageBitmap(),"Firma",Modifier.fillMaxSize())
        for(corner in listOf(Alignment.TopStart,Alignment.TopEnd,Alignment.BottomStart,Alignment.BottomEnd)){
            val direction=if(corner==Alignment.TopStart||corner==Alignment.BottomStart)-1 else 1
            Box(Modifier.align(corner).size(20.dp).pointerInput(bitmap,corner,pagePx){detectDragGestures{change,delta->change.consume();resize((currentW+direction*delta.x/pagePx).coerceIn(.05f,.9f))}},contentAlignment=Alignment.Center){
                Box(Modifier.size(9.dp).background(Color.White,CircleShape).border(2.dp,Color(0xFF1976D2),CircleShape))
            }
        }
    }
}
