package org.ecopiensa.ecooffice;
import java.nio.charset.StandardCharsets;
import java.util.List;

final class CsvSaveFixtures {
  static void quoting() {
    String result = new String(CsvSave.encode(List.of(List.of("Tuluá","a,b","a\"b","a\nb",""),List.of("x")),','), StandardCharsets.UTF_8);
    String expected = "Tuluá,\"a,b\",\"a\"\"b\",\"a\nb\",\"\"\r\nx\r\n";
    if(!expected.equals(result)) throw new AssertionError(result);
    String semicolon = new String(CsvSave.encode(List.of(List.of("a;b","a,b","=2+3")),';'), StandardCharsets.UTF_8);
    if(!"\"a;b\";a,b;=2+3\r\n".equals(semicolon)) throw new AssertionError(semicolon);
  }
  static void limits() {
    rejects(List.of(List.of("x".repeat(500001))),',');
    rejects(List.of(List.of("x")),'|');
    rejects(java.util.Collections.nCopies(201,List.of("x")),',');
    rejects(List.of(java.util.Collections.nCopies(51,"x")),',');
    rejects(List.of(List.of("x"+(char)0)),',');
    rejects(List.of(List.of("x"+(char)0xD800)),',');
    rejects(List.of(List.of("\"".repeat(300000))),',');
    if(CsvSave.encode(List.of(),',').length!=0) throw new AssertionError("Empty export");
  }
  static void rejects(List<? extends List<String>> rows,char separator) {
    try { CsvSave.encode(rows,separator); } catch(IllegalArgumentException expected) { return; }
    throw new AssertionError("Invalid CSV accepted");
  }
  public static void main(String[] args) {
    quoting(); System.out.println("PASS CSV quoting, multiline, UTF-8, delimiters and values");
    limits(); System.out.println("PASS CSV export limits");
  }
}
