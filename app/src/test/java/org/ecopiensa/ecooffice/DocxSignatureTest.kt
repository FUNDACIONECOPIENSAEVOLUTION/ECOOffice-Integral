package org.ecopiensa.ecooffice
import org.junit.Test
import org.junit.Assert.*
class DocxSignatureTest {
 @Test fun placement(){val b=DocxSignature.placement(12000,16000,2f,1f,1f,.5f);assertArrayEquals(longArrayOf(3810000,8255000,3810000,1905000),b)}
 @Test(expected=IllegalArgumentException::class) fun invalid(){DocxSignature.placement(12000,16000,0f,0f,0f,.5f)}
}
