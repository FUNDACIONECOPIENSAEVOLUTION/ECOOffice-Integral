package org.ecopiensa.ecooffice

import android.content.Context
import android.graphics.Bitmap
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import java.io.OutputStream

internal object EcoSearchablePdf {
    fun write(context:Context,pages:List<Bitmap>,language:String,output:OutputStream,onPage:(Int)->Unit={}):Int {
        require(pages.size in 1..20)
        PDFBoxResourceLoader.init(context.applicationContext)
        var count=0
        PDDocument().use { document ->
            for((index,image) in pages.withIndex()){
                onPage(index+1)
                val words=EcoOcr.words(context,image,language)
                val w=if(image.width>image.height)842f else 595f
                val h=if(image.width>image.height)595f else 842f
                val scale=minOf((w-36f)/image.width,(h-36f)/image.height)
                val dw=image.width*scale;val dh=image.height*scale
                val left=(w-dw)/2;val bottom=(h-dh)/2
                val page=PDPage(PDRectangle(w,h))
                document.addPage(page)
                val picture=JPEGFactory.createFromImage(document,image,.9f)
                val font=PDType1Font.HELVETICA
                PDPageContentStream(document,page).use { stream ->
                    stream.drawImage(picture,left,bottom,dw,dh)
                    for(word in words){
                        val x1=word.left.coerceIn(0,image.width)
                        val x2=word.right.coerceIn(0,image.width)
                        val y1=word.top.coerceIn(0,image.height)
                        val y2=word.bottom.coerceIn(0,image.height)
                        if(x2<=x1||y2<=y1)continue
                        // Standard WinAnsi font supports common Spanish accents; skip unsupported words.
                        val width=try{font.getStringWidth(word.text)/1000f}catch(_:IllegalArgumentException){continue}
                        if(width<=0f)continue
                        val size=(y2-y1)*scale*.85f
                        val horizontal=((x2-x1)*scale/(width*size)*100f).coerceIn(10f,1000f)
                        stream.beginText()
                        stream.setRenderingMode(RenderingMode.NEITHER)
                        stream.setFont(font,size)
                        stream.setHorizontalScaling(horizontal)
                        stream.newLineAtOffset(left+x1*scale,bottom+(image.height-y2)*scale)
                        stream.showText(word.text)
                        stream.endText()
                        count++
                    }
                }
            }
            document.save(output)
        }
        return count
    }
}
