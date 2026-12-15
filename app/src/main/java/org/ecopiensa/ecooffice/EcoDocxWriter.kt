package org.ecopiensa.ecooffice

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// Minimal interoperable DOCX; deliberately does not claim to preserve source layout.
internal object EcoDocxWriter {
    private fun escape(s:String):String = buildString {
        for(c in s) when(c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            else -> if(c=='\t' || c=='\n' || c=='\r' || c >= ' ' && c!='\uFFFE' && c!='\uFFFF') append(c)
        }
    }
    fun write(text:String,output:OutputStream) {
        require(text.length<=500000) {"Máximo 500.000 caracteres"}
        val paragraphs=text.replace("\r\n","\n").replace('\r','\n').split('\n')
        ZipOutputStream(output).use { zip ->
            fun entry(name:String,value:String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(value.toByteArray(Charsets.UTF_8));zip.closeEntry()
            }
            entry("[Content_Types].xml","""<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""")
            entry("_rels/.rels","""<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""")
            zip.putNextEntry(ZipEntry("word/document.xml"))
            fun emit(s:String){zip.write(s.toByteArray(Charsets.UTF_8))}
            emit("""<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")
            for(p in paragraphs) {
                emit("<w:p><w:r>")
                p.split('\t').forEachIndexed { i,t ->
                    if(i>0) emit("<w:tab/>")
                    emit("<w:t xml:space=\"preserve\">"+escape(t)+"</w:t>")
                }
                emit("</w:r></w:p>")
            }
            emit("""<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="720" w:footer="720" w:gutter="0"/></w:sectPr></w:body></w:document>""")
            zip.closeEntry()
        }
    }
}
