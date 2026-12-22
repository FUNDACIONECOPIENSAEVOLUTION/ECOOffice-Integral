package org.ecopiensa.ecooffice;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;

final class XlsxEditorFixtures {
    private static final String X="http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String R="http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PR="http://schemas.openxmlformats.org/package/2006/relationships";
    private static Map<String,byte[]> parts() {
        Map<String,String> xml=new LinkedHashMap<>();
        xml.put("xl/workbook.xml","<workbook xmlns='"+X+"' xmlns:r='"+R+"'><sheets><sheet name='Ventas' r:id='B'/><sheet name='Otra' r:id='A'/></sheets><calcPr calcMode='auto'/></workbook>");
        xml.put("xl/_rels/workbook.xml.rels","<Relationships xmlns='"+PR+"'><Relationship Id='A' Type='"+R+"/worksheet' Target='worksheets/sheet1.xml'/><Relationship Id='B' Type='"+R+"/worksheet' Target='/xl/worksheets/sheet2.xml'/></Relationships>");
        xml.put("xl/worksheets/sheet1.xml","<worksheet xmlns='"+X+"'><sheetData><row r='1'><c r='A1' t='inlineStr'><is><t>Otra hoja</t></is></c></row></sheetData></worksheet>");
        xml.put("xl/worksheets/sheet2.xml","<worksheet xmlns='"+X+"'><sheetData><row r='1'><c r='A1' s='4' t='s'><v>0</v></c><c r='B1' s='3'><v>25</v></c><c r='C1'><f>B1*2</f><v>50</v></c><c r='D1' t='s'><v>1</v></c><c r='E1' t='inlineStr'><is><t>Combinada</t></is></c></row></sheetData><mergeCells count='1'><mergeCell ref='E1:F1'/></mergeCells></worksheet>");
        xml.put("xl/sharedStrings.xml","<sst xmlns='"+X+"' count='2' uniqueCount='2'><si><t>Original</t></si><si><r><rPr><b/></rPr><t>Negrita</t></r></si></sst>");
        xml.put("xl/styles.xml","<styleSheet xmlns='"+X+"'/>");
        Map<String,byte[]> all=new LinkedHashMap<>();
        xml.forEach((k,v)->all.put(k,v.getBytes(StandardCharsets.UTF_8)));
        all.put("xl/media/image1.png",new byte[]{1,2,3,4,5});
        return all;
    }
    private static File file(Map<String,byte[]> entries) throws Exception {
        File file=File.createTempFile("eco-xlsx-test",".xlsx");
        try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(file))) {
            for(Map.Entry<String,byte[]> e:entries.entrySet()){
                out.putNextEntry(new ZipEntry(e.getKey()));out.write(e.getValue());out.closeEntry();
            }
        }
        return file;
    }
    private static byte[] part(byte[] zip,String path) throws Exception {
        try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(zip))){
            for(ZipEntry e;(e=in.getNextEntry())!=null;)if(path.equals(e.getName()))return in.readAllBytes();
        }
        throw new AssertionError(path);
    }
    private static String xml(byte[] zip,String path)throws Exception{return new String(part(zip,path),StandardCharsets.UTF_8);}
    private static void eq(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError("Expected "+a+" got "+b);}
    private static void check(boolean x){if(!x)throw new AssertionError("Condition failed");}
    private static XlsxEditor.Edit edit(int c,String value,boolean numeric){return new XlsxEditor.Edit("Ventas",0,c,value,numeric);}
    static void copiesOnly() throws Exception {
        Map<String,byte[]> parts=parts();File f=file(parts);
        try {
            byte[] original=Files.readAllBytes(f.toPath());
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            XlsxEditor.write(f,out,List.of(edit(0,"=literal & Tuluá",false),edit(1,"12.5",true)));
            byte[] bytes=out.toByteArray();check(Arrays.equals(original,Files.readAllBytes(f.toPath())));
            SpreadsheetPreview.Book changed=SpreadsheetPreview.read(new ByteArrayInputStream(bytes),false);
            eq("Ventas",changed.sheets.get(0).name);eq("=literal & Tuluá",changed.sheets.get(0).rows.get(0).get(0));
            eq("12.5",changed.sheets.get(0).rows.get(0).get(1));
            eq("50 [fórmula]",changed.sheets.get(0).rows.get(0).get(2));
            eq("Otra hoja",changed.sheets.get(1).rows.get(0).get(0));
            for(String path:List.of("xl/styles.xml","xl/media/image1.png","xl/worksheets/sheet1.xml","xl/_rels/workbook.xml.rels"))
                check(Arrays.equals(parts.get(path),part(bytes,path)));
            String sheet=xml(bytes,"xl/worksheets/sheet2.xml");
            check(sheet.contains("s=\"4\"")&&sheet.contains("s=\"3\"")&&sheet.contains("B1*2"));
            String workbook=xml(bytes,"xl/workbook.xml");
            check(workbook.contains("fullCalcOnLoad=\"1\"")&&workbook.contains("forceFullCalc=\"1\""));
            check(!xml(bytes,"xl/sharedStrings.xml").contains(" count="));
        } finally {f.delete();}
    }
    static void rejectsUnsafe() throws Exception {
        File f=file(parts());
        try {
            for(XlsxEditor.Edit bad:List.of(edit(2,"42",true),edit(3,"plain",false),edit(4,"merged",false),edit(8,"absent",false),
                    edit(1,"1e999",true),edit(1,"1e-999",true),edit(1,"1234567890123456",true),edit(1,"x"+(char)0,false),edit(1,"x"+(char)0xd800,false))){
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                boolean rejected=false;
                try{XlsxEditor.write(f,out,List.of(edit(0,"valid",false),bad));}catch(Exception e){rejected=true;}
                check(rejected);eq(0,out.size());
            }
        }finally{f.delete();}
        Map<String,byte[]> protectedParts=parts();
        String sheet=new String(protectedParts.get("xl/worksheets/sheet2.xml"),StandardCharsets.UTF_8).replace("</sheetData>","</sheetData><sheetProtection sheet='1'/>");
        protectedParts.put("xl/worksheets/sheet2.xml",sheet.getBytes(StandardCharsets.UTF_8)); File protectedFile=file(protectedParts);
        try {boolean rejected=false;try{XlsxEditor.write(protectedFile,new ByteArrayOutputStream(),List.of(edit(0,"new",false)));}catch(IOException e){rejected=true;}check(rejected);}finally{protectedFile.delete();}
        Map<String,byte[]> signed=parts();signed.put("_xmlsignatures/sig1.xml",new byte[]{1});File s=file(signed);
        try{boolean rejected=false;try{XlsxEditor.write(s,new ByteArrayOutputStream(),List.of(edit(0,"new",false)));}catch(IOException e){rejected=true;}check(rejected);}finally{s.delete();}
    }
    static void snapshotDigest() throws Exception {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        eq("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",XlsxEditor.snapshot(new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8)),out));
        eq("abc",out.toString("UTF-8"));
    }
    public static void main(String[] args)throws Exception{
        copiesOnly();System.out.println("PASS XLSX edit/read roundtrip; preserve styles, other sheets, binary parts and formulas");
        rejectsUnsafe();System.out.println("PASS reject formula, merged, rich, absent, invalid numbers/XML and signed package");
        snapshotDigest();System.out.println("PASS snapshot SHA256");
    }
}
