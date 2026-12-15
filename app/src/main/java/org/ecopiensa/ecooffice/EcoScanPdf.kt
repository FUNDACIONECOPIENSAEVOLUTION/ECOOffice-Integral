package org.ecopiensa.ecooffice

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import java.io.OutputStream

internal object EcoScanPdf {
    fun write(pages:List<Bitmap>,output:OutputStream){
        require(pages.size in 1..20)
        val pdf=PdfDocument()
        try {
            for((index,image) in pages.withIndex()){
                require(image.width>0&&image.height>0&&!image.isRecycled)
                val landscape=image.width>image.height
                val w=if(landscape)842 else 595
                val h=if(landscape)595 else 842
                val page=pdf.startPage(PdfDocument.PageInfo.Builder(w,h,index+1).create())
                try{
                    page.canvas.drawColor(Color.WHITE)
                    val margin=18f
                    val scale=minOf((w-2*margin)/image.width,(h-2*margin)/image.height)
                    val dw=image.width*scale;val dh=image.height*scale
                    val left=(w-dw)/2;val top=(h-dh)/2
                    page.canvas.drawBitmap(image,null,RectF(left,top,left+dw,top+dh),Paint(Paint.FILTER_BITMAP_FLAG))
                }finally{pdf.finishPage(page)}
            }
            pdf.writeTo(output)
        }finally{pdf.close()}
    }
}
