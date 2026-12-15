package org.ecopiensa.ecooffice

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper

internal object EcoPdfTools {
    private fun <T> read(context: Context, source: Uri, block: (PDDocument) -> T): T {
        PDFBoxResourceLoader.init(context.applicationContext)
        val input = context.contentResolver.openInputStream(source) ?: error("PDF inaccesible")
        return input.use { stream -> PDDocument.load(stream).use(block) }
    }
    fun pageText(context: Context, source: Uri, pageIndex: Int): String =
        read(context,source) { doc ->
            require(pageIndex in 0 until doc.numberOfPages)
            PDFTextStripper().apply { startPage=pageIndex+1; endPage=pageIndex+1 }.getText(doc).take(100000)
        }
    fun addImage(context:Context,source:Uri,target:Uri,image:Uri,pageIndex:Int,x:Float,y:Float,width:Float) {
        require(source!=target && image!=target)
        val resolver=context.contentResolver
        val opts=android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds=true }
        (resolver.openInputStream(image) ?: error("Imagen inaccesible")).use { android.graphics.BitmapFactory.decodeStream(it,null,opts) }
        require(opts.outWidth>0 && opts.outHeight>0)
        var sample=1
        while(maxOf(opts.outWidth,opts.outHeight)/sample>2048) sample*=2
        val bitmap=resolver.openInputStream(image)?.use { android.graphics.BitmapFactory.decodeStream(it,null,android.graphics.BitmapFactory.Options().apply{inSampleSize=sample}) } ?: error("Imagen inválida")
        try { addBitmap(context,source,target,bitmap,pageIndex,x,y,width) } finally {bitmap.recycle()}
    }
    fun addBitmap(context:Context,source:Uri,target:Uri,bitmap:android.graphics.Bitmap,pageIndex:Int,x:Float,y:Float,width:Float) {
        require(source!=target)
        val resolver=context.contentResolver
            read(context,source) { doc ->
                require(pageIndex in 0 until doc.numberOfPages)
                val page=doc.getPage(pageIndex)
                require(page.rotation % 360 == 0) {"Por ahora solo páginas sin rotación"}
                val box=page.cropBox
                val b=NativeCore.imagePlacement(box.width,box.height,bitmap.width.toFloat()/bitmap.height,x,y,width) ?: error("Posición inválida")
                val stamp=com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory.createFromImage(doc,bitmap)
                PDPageContentStream(doc,page,PDPageContentStream.AppendMode.APPEND,true,true).use { c ->
                    c.drawImage(stamp,box.lowerLeftX+b[0],box.lowerLeftY+b[1],b[2],b[3])
                }
                val out=resolver.openOutputStream(target,"wt") ?: error("Destino inaccesible")
                out.use { doc.save(it) }
            }
    }
    fun exportDocx(context:Context,source:Uri,target:Uri) {
        require(source!=target)
        val text=read(context,source) { doc ->
            require(doc.numberOfPages in 1..300)
            val writer=object:java.io.Writer() {
                val text=StringBuilder()
                override fun write(cbuf:CharArray,off:Int,len:Int) { require(text.length+len<=500000) {"Texto demasiado extenso"}; text.append(cbuf,off,len) }
                override fun flush(){}
                override fun close(){}
            }
            PDFTextStripper().writeText(doc,writer)
            writer.text.toString()
        }
        require(text.isNotBlank()) {"PDF sin texto digital: necesita OCR"}
        val out=context.contentResolver.openOutputStream(target,"wt") ?: error("Destino inaccesible")
        out.use { EcoDocxWriter.write(text,it) }
    }
    fun extractText(context: Context, source: Uri, target: Uri) {
        require(source != target)
        read(context, source) { doc ->
            require(doc.numberOfPages <= 300)
            val out = context.contentResolver.openOutputStream(target,"wt") ?: error("Destino inaccesible")
            out.bufferedWriter(Charsets.UTF_8).use { writer ->
                PDFTextStripper().writeText(doc,writer)
            }
        }
    }
    fun addText(context: Context, source: Uri, target: Uri, pageIndex: Int, text: String) {
        require(source != target)
        require(text.isNotBlank() && text.length <= 120)
        read(context, source) { doc ->
            require(pageIndex in 0 until doc.numberOfPages)
            val page = doc.getPage(pageIndex)
            val box = page.cropBox
            val font = PDType1Font.HELVETICA
            val size = 12f
            require(font.getStringWidth(text)*size/1000f <= box.width-48f) { "Texto demasiado largo para la página" }
            PDPageContentStream(doc,page,PDPageContentStream.AppendMode.APPEND,true,true).use { content ->
                content.beginText()
                content.setFont(font,size)
                content.newLineAtOffset(box.lowerLeftX+24f,box.lowerLeftY+24f)
                content.showText(text)
                content.endText()
            }
            val out = context.contentResolver.openOutputStream(target,"wt") ?: error("Destino inaccesible")
            out.use { doc.save(it) }
        }
    }
}
