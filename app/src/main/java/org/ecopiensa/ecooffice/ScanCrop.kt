package org.ecopiensa.ecooffice
internal data class ScanCrop(val x:Int,val y:Int,val width:Int,val height:Int)
internal fun scanCrop(w:Int,h:Int,left:Float,top:Float,right:Float,bottom:Float):ScanCrop {
    require(w>0&&h>0)
    require(listOf(left,top,right,bottom).all{it.isFinite()&&it in 0f..0.4f})
    val x=(w*left).toInt();val y=(h*top).toInt()
    return ScanCrop(x,y,(w-x-(w*right).toInt()).coerceAtLeast(1),(h-y-(h*bottom).toInt()).coerceAtLeast(1))
}
