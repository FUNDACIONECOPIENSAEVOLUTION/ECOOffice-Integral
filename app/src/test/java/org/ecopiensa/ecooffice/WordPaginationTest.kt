package org.ecopiensa.ecooffice
import org.junit.Test
import org.junit.Assert.*
class WordPaginationTest {
 @Test fun preservesParagraphsAndExplicitBreaks(){
  val a=WordParagraph(listOf(WordRun("uno")),"left",emptyList(),false)
  val b=a.copy(runs=listOf(WordRun("dos")),breakBefore=true)
  val doc=WordStructure(listOf(a,b),emptyList(),emptyList(),emptyMap(),11906,16838,listOf(720,720,720,720))
  val pages=paginateWord(doc)
  assertEquals(2,pages.size);assertEquals(1,pages[1].firstParagraph);assertEquals(doc.body,pages.flatMap{it.paragraphs})
 }
}
