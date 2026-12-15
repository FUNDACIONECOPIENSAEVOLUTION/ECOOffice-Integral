package org.ecopiensa.ecooffice

import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

internal fun readOdtText(input: InputStream): String {
    val xml = ZipInputStream(input).use { zip ->
        var total = 0
        var entries = 0
        val buf = ByteArray(8192)
        while (true) {
            val entry = zip.nextEntry ?: error("ODT sin content.xml")
            require(++entries <= 4096) { "Demasiadas entradas ZIP" }
            val out = ByteArrayOutputStream()
            while (true) {
                val n = zip.read(buf)
                if (n < 0) break
                total += n
                require(total <= 32 * 1024 * 1024) { "ODT demasiado grande" }
                if (entry.name == "content.xml") {
                    require(out.size() + n <= 8 * 1024 * 1024) { "XML demasiado grande" }
                    out.write(buf, 0, n)
                }
            }
            if (entry.name == "content.xml") return@use out.toByteArray()
        }
        @Suppress("UNREACHABLE_CODE")
        error("ODT sin contenido")
    }
    val factory = SAXParserFactory.newInstance().apply {
        isNamespaceAware = true
        setFeature("http://xml.org/sax/features/external-general-entities", false)
        setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }
    val textNs = "urn:oasis:names:tc:opendocument:xmlns:text:1.0"
    val officeNs = "urn:oasis:names:tc:opendocument:xmlns:office:1.0"
    val out = StringBuilder()
    var body = 0
    var paragraph = 0
    fun append(s: String) {
        require(out.length + s.length <= 500000) { "Texto demasiado extenso" }
        out.append(s)
    }
    factory.newSAXParser().parse(xml.inputStream(), object : DefaultHandler() {
        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            if (uri == officeNs && localName == "text") body++
            if (body == 0 || uri != textNs) return
            when (localName) {
                "p", "h" -> paragraph++
                "tab" -> if (paragraph > 0) append("\t")
                "line-break" -> if (paragraph > 0) append("\n")
                "s" -> if (paragraph > 0) {
                    val count = attributes.getValue(textNs, "c")?.toIntOrNull() ?: 1
                    require(count in 1..500000 && count <= 500000 - out.length)
                    append(" ".repeat(count))
                }
            }
        }
        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (body > 0 && paragraph > 0) append(String(ch, start, length))
        }
        override fun endElement(uri: String, localName: String, qName: String) {
            if (body > 0 && uri == textNs && localName in listOf("p", "h")) {
                append("\n")
                paragraph--
            }
            if (uri == officeNs && localName == "text") body--
        }
    })
    return out.toString()
}
