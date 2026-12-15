package org.ecopiensa.ecooffice
import org.junit.Test
import org.junit.Assert.*
import java.io.ByteArrayOutputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
class WordStructureTest {
 @Test fun readsMarginsAndRuns(){
  val out=ByteArrayOutputStream()
  ZipOutputStream(out).use{z->
   z.putNextEntry(ZipEntry("word/document.xml"))
   z.write("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:rPr><w:b/><w:sz w:val="28"/></w:rPr><w:t>Hola mundo</w:t></w:r></w:p><w:sectPr><w:pgSz w:w="12240" w:h="15840"/><w:pgMar w:left="720"/></w:sectPr></w:body></w:document>""".toByteArray());z.closeEntry()
  }
  val doc=readWordStructure(out.toByteArray().inputStream())
  assertEquals(12240,doc.width);assertEquals(720,doc.margins[0]);assertEquals("Hola mundo",doc.body[0].runs[0].text);assertTrue(doc.body[0].runs[0].bold)
 }
}
