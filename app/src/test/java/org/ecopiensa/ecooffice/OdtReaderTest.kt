package org.ecopiensa.ecooffice

import org.junit.Test
import org.junit.Assert.*
import java.io.ByteArrayOutputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

class OdtReaderTest {
    private fun zip(xml: String, name: String = "content.xml") = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry(name))
            z.write(xml.toByteArray())
            z.closeEntry()
        }
    }.toByteArray().inputStream()

    @Test fun readsParagraphsAndSpaces() {
        val xml = """<o:document-content xmlns:o="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:t="urn:oasis:names:tc:opendocument:xmlns:text:1.0"><o:body><o:text><t:h>Título</t:h><t:p>Hola<t:s t:c="2"/>mundo<t:tab/>fin</t:p></o:text></o:body></o:document-content>"""
        assertEquals("Título\nHola  mundo\tfin\n", readOdtText(zip(xml)))
    }
    @Test fun rejectsDoctype() {
        assertTrue(runCatching { readOdtText(zip("""<!DOCTYPE x [<!ENTITY e SYSTEM "file:///etc/passwd">]><x>&e;</x>""")) }.isFailure)
    }
    @Test fun rejectsMissingContent() {
        assertTrue(runCatching { readOdtText(zip("<x/>", "other.xml")) }.isFailure)
    }
}
