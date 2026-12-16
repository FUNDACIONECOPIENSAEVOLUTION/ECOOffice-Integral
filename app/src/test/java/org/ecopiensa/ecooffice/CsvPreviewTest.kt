package org.ecopiensa.ecooffice
import org.junit.Assert.*
import org.junit.Test
class CsvPreviewTest {
 @Test fun quotedFields() {
  val r = readCsvPreview("a,b\r\n\"x,y\",\"a\"\"b\"\r\n\"multi\nline\",z".reader())
  assertEquals(listOf(listOf("a","b"),listOf("x,y","a\"b"),listOf("multi\nline","z")),r.rows)
  assertFalse(r.truncated)
 }
 @Test fun limitsAndBom() {
  val r = readCsvPreview("\uFEFFa;b\n1;2\n3;4".reader(), ';', maxRows=2)
  assertEquals(listOf(listOf("a","b"),listOf("1","2")),r.rows)
  assertTrue(r.truncated)
 }
 @Test(expected=IllegalArgumentException::class) fun malformed() { readCsvPreview("\"unfinished".reader()) }
 @Test fun emptyAndTrailing() {
  assertTrue(readCsvPreview("".reader()).rows.isEmpty())
  assertEquals(listOf(listOf("a","")),readCsvPreview("a,".reader()).rows)
 }
 @Test fun saveAndReopen() {
  val rows = listOf(listOf("Tuluá", "a;b", "a\"b", "multi\nline", ""), listOf("x"))
  val encoded = CsvSave.encode(rows, ';').toString(Charsets.UTF_8)
  val result = readCsvPreview(encoded.reader(), ';')
  assertEquals(rows, result.rows)
  assertFalse(result.truncated)
 }
 @Test fun fullRowLimitWithCrlf() {
  val rows = List(200) { listOf("fila ${it+1}") }
  val encoded = CsvSave.encode(rows, ',').toString(Charsets.UTF_8)
  val result = readCsvPreview(encoded.reader())
  assertEquals(rows, result.rows)
  assertFalse(result.truncated)
  assertTrue(readCsvPreview((encoded+"extra\r\n").reader()).truncated)
 }
}
