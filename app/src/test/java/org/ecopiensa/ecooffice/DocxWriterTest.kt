package org.ecopiensa.ecooffice
import org.junit.Test
import org.junit.Assert.*
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
class DocxWriterTest {
    @Test fun validPackage() {
        val out=ByteArrayOutputStream()
        EcoDocxWriter.write("Español & English <ok>\tuno\ndos",out)
        val entries=mutableMapOf<String,ByteArray>()
        ZipInputStream(out.toByteArray().inputStream()).use { z ->
            while(true){val e=z.nextEntry ?: break; entries[e.name]=z.readBytes()}
        }
        assertEquals(setOf("[Content_Types].xml","_rels/.rels","word/document.xml"),entries.keys)
        val factory=DocumentBuilderFactory.newInstance().apply{isNamespaceAware=true}
        for(bytes in entries.values) factory.newDocumentBuilder().parse(bytes.inputStream())
        val xml=String(entries.getValue("word/document.xml"),Charsets.UTF_8)
        assertTrue(xml.contains("Español &amp; English &lt;ok&gt;"))
        assertTrue(xml.contains("<w:tab/>"))
        assertTrue(xml.contains("dos"))
    }
    @Test(expected=IllegalArgumentException::class) fun bounded(){EcoDocxWriter.write("a".repeat(500001),ByteArrayOutputStream())}
}
