package org.ecopiensa.ecooffice
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.File

internal object EcoCapture {
    fun decode(file:File):Bitmap {
        require(file.isFile && file.length() in 1..80_000_000L){"Captura vacía o demasiado grande"}
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeFile(file.absolutePath,bounds)
        require(bounds.outWidth>0&&bounds.outHeight>0){"Imagen inválida"}
        var sample=1
        while((bounds.outWidth.toLong()/sample)*(bounds.outHeight.toLong()/sample)>4_000_000L)sample*=2
        val raw=BitmapFactory.decodeFile(file.absolutePath,BitmapFactory.Options().apply{inSampleSize=sample})?:error("No se pudo leer la fotografía")
        val orientation=runCatching{ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)}.getOrDefault(1)
        val matrix=Matrix()
        when(orientation){
            2->matrix.setScale(-1f,1f)
            3->matrix.setRotate(180f)
            4->matrix.setScale(1f,-1f)
            5->{matrix.setRotate(90f);matrix.postScale(-1f,1f)}
            6->matrix.setRotate(90f)
            7->{matrix.setRotate(-90f);matrix.postScale(-1f,1f)}
            8->matrix.setRotate(-90f)
        }
        val result=if(matrix.isIdentity)raw else Bitmap.createBitmap(raw,0,0,raw.width,raw.height,matrix,true)
        require(result.width.toLong()*result.height<=4_000_000L){"Imagen excede el límite de procesamiento"}
        return result
    }
}
