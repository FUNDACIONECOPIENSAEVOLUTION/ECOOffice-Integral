package org.ecopiensa.ecooffice
import org.junit.Test
import org.junit.Assert.*
import java.io.ByteArrayOutputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
class SlidesReaderTest {
    private fun zip(vararg entries:Pair<String,String>):ByteArray {
        val out=ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> entries.forEach { (name,xml) -> z.putNextEntry(ZipEntry(name));z.write(xml.toByteArray());z.closeEntry() } }
        return out.toByteArray()
    }
    @Test fun pptxText() {
        fun xml(t:String)="<a:p xmlns:a='http://schemas.openxmlformats.org/drawingml/2006/main'><a:r><a:t>$t</a:t></a:r></a:p>"
        assertEquals(listOf("Uno\n","Dos\n"),readSlides(zip("ppt/slides/slide2.xml" to xml("Dos"),"ppt/slides/slide1.xml" to xml("Uno")).inputStream(),false))
    }
    @Test(expected=Exception::class) fun rejectsDoctype() {
        readSlides(zip("ppt/slides/slide1.xml" to "<!DOCTYPE x [<!ENTITY e 'bad'>]><x>&e;</x>").inputStream(),false)
    }
}
