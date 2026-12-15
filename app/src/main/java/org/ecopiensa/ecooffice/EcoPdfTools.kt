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
