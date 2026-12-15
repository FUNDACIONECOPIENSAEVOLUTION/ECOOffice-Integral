package org.ecopiensa.ecooffice
import org.junit.Test
import org.junit.Assert.*
class OfficeXmlTest {
 @Test fun acceptsNormalXml(){assertEquals("root",parseOfficeXml("<root>ok</root>".toByteArray()).documentElement.localName)}
 @Test fun rejectsDtd(){for(cs in listOf(Charsets.UTF_8,Charsets.UTF_16LE,Charsets.UTF_16BE)){assertTrue(runCatching{parseOfficeXml("""<!DOCTYPE root [<!ENTITY x SYSTEM "file:///etc/passwd">]><root>&x;</root>""".toByteArray(cs))}.isFailure)}}
}
