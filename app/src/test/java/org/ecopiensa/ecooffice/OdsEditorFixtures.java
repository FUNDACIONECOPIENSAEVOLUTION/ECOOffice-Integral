package org.ecopiensa.ecooffice;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import org.w3c.dom.Element;

final class OdsEditorFixtures {
    private static final String O="urn:oasis:names:tc:opendocument:xmlns:office:1.0";
    private static final String T="urn:oasis:names:tc:opendocument:xmlns:table:1.0";
    private static final String TX="urn:oasis:names:tc:opendocument:xmlns:text:1.0";
    private static final String M="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0";
    private static final String MIME="application/vnd.oasis.opendocument.spreadsheet";
    private static Map<String,byte[]> parts(){
        Map<String,byte[]> parts=new LinkedHashMap<>();
        parts.put("mimetype",MIME.getBytes(StandardCharsets.US_ASCII));
        String xml="<office:document-content xmlns:office='"+O+"' xmlns:table='"+T+"' xmlns:text='"+TX+"'><office:body><office:spreadsheet>"
            +"<table:table table:name='Ventas'><table:table-row-group><table:table-row>"
            +"<table:table-cell office:value-type='string' table:style-name='ce1'><text:p>Original</text:p></table:table-cell>"
            +"<table:table-cell table:number-columns-repeated='2'/>"
            +"<table:table-cell office:value-type='float' office:value='42' table:style-name='ce2'><text:p>42</text:p></table:table-cell>"
            +"<table:table-cell table:formula='of:=D1*2' office:value-type='float' office:value='84'><text:p>84</text:p></table:table-cell>"
            +"<table:table-cell table:number-columns-spanned='2'><text:p>Combinada</text:p></table:table-cell><table:covered-table-cell/>"
            +"<table:table-cell><text:p><text:span>Rico</text:span></text:p></table:table-cell></table:table-row></table:table-row-group>"
            +"<table:table-row table:number-rows-repeated='3'><table:table-cell><text:p>Repetida</text:p></table:table-cell></table:table-row></table:table>"
            +"<table:table table:name='Otra'><table:table-row><table:table-cell><text:p>Segunda</text:p></table:table-cell></table:table-row></table:table>"
            +"</office:spreadsheet></office:body></office:document-content>";
        parts.put("content.xml",xml.getBytes(StandardCharsets.UTF_8));
        parts.put("META-INF/manifest.xml",("<manifest:manifest xmlns:manifest='"+M+"'><manifest:file-entry manifest:full-path='/' manifest:media-type='"+MIME+"'/></manifest:manifest>").getBytes(StandardCharsets.UTF_8));
        parts.put("styles.xml","<styles/>".getBytes(StandardCharsets.UTF_8));return parts;
    }
    private static File create(Map<String,byte[]> parts)throws Exception{
        File f=File.createTempFile("eco-ods-test",".ods");
        try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(f))){
            for(Map.Entry<String,byte[]> e:parts.entrySet()){
                ZipEntry z=new ZipEntry(e.getKey());out.putNextEntry(z);out.write(e.getValue());out.closeEntry();
            }
        }return f;
    }
    private static XlsxEditor.Edit edit(int r,int c,String v,boolean numeric){return new XlsxEditor.Edit("Ventas",r,c,v,numeric);}
    private static void eq(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError("Expected "+a+" got "+b);}
    private static void check(boolean b){if(!b)throw new AssertionError("Condition failed");}
    static void copiesOnly()throws Exception{
        Map<String,byte[]> parts=parts();File f=create(parts), result=File.createTempFile("eco-ods-result",".ods");
        try{
            byte[] original=Files.readAllBytes(f.toPath());
            String value="  texto & =literal\t¡Tuluá!\nfin ";
            try(OutputStream out=new FileOutputStream(result)){OdsEditor.write(f,out,List.of(edit(0,0,value,false),edit(0,3,"12.5",true),new XlsxEditor.Edit("Otra",0,0,"Actualizada",false)));}
            check(Arrays.equals(original,Files.readAllBytes(f.toPath())));
            try(InputStream in=new FileInputStream(result)){
                SpreadsheetPreview.Book book=SpreadsheetPreview.read(in,true);
                eq(value,book.sheets.get(0).rows.get(0).get(0));eq("12.5",book.sheets.get(0).rows.get(0).get(3));
                eq("84 [fórmula]",book.sheets.get(0).rows.get(0).get(4));eq("Actualizada",book.sheets.get(1).rows.get(0).get(0));
            }
            try(ZipFile zip=new ZipFile(result)){
                ZipEntry mime=zip.entries().nextElement();eq("mimetype",mime.getName());eq(ZipEntry.STORED,mime.getMethod());check(mime.getExtra()==null||mime.getExtra().length==0);
                for(String part:List.of("styles.xml","META-INF/manifest.xml"))check(Arrays.equals(parts.get(part),XlsxEditor.readPart(zip,part)));
                Element root=XlsxEditor.xml(zip,"content.xml");
                Element cell=(Element)root.getElementsByTagNameNS(T,"table-cell").item(0);
                eq("ce1",cell.getAttributeNS(T,"style-name"));eq("string",cell.getAttributeNS(O,"value-type"));
            }
        }finally{f.delete();result.delete();}
    }
    private static void rejects(File f,XlsxEditor.Edit e)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try{OdsEditor.write(f,out,List.of(e));throw new AssertionError("Unsafe edit accepted");}
        catch(IOException|IllegalArgumentException expected){check(out.size()==0);}
    }
    static void protectsCellsAndPackages()throws Exception{
        File f=create(parts());
        try{for(XlsxEditor.Edit e:List.of(edit(0,1,"repetida",false),edit(0,4,"formula",false),edit(0,5,"merge",false),edit(0,6,"covered",false),edit(0,7,"rich",false),edit(1,0,"row",false),edit(8,0,"absent",false),edit(0,3,"1e999",true)))rejects(f,e);}
        finally{f.delete();}
        for(String mode:List.of("matrix","protected","macros","encrypted","signature")){
            Map<String,byte[]> parts=parts();
            if(mode.equals("macros"))parts.put("Basic/script.xml",new byte[]{0});
            else if(mode.equals("signature"))parts.put("META-INF/documentsignatures.xml",new byte[]{0});
            else if(mode.equals("encrypted")){
                String manifest=new String(parts.get("META-INF/manifest.xml"),StandardCharsets.UTF_8).replace("</manifest:manifest>","<manifest:encryption-data/></manifest:manifest>");
                parts.put("META-INF/manifest.xml",manifest.getBytes(StandardCharsets.UTF_8));
            }else{
                String xml=new String(parts.get("content.xml"),StandardCharsets.UTF_8);
                xml=mode.equals("matrix")?xml.replace("table:formula=", "table:number-matrix-columns-spanned='2' table:formula="):xml.replace("table:name='Ventas'", "table:name='Ventas' table:protected='true'");
                parts.put("content.xml",xml.getBytes(StandardCharsets.UTF_8));
            }
            f=create(parts);try{rejects(f,edit(0,0,"no",false));}finally{f.delete();}
        }
    }
    public static void main(String[] args)throws Exception{copiesOnly();protectsCellsAndPackages();System.out.println("ODS round-trip, original intacto, celdas y paquetes protegidos: OK");}
}
