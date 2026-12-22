package org.ecopiensa.ecooffice;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

final class SlidesPreviewFixtures{
    private static final String P="http://schemas.openxmlformats.org/presentationml/2006/main";
    private static final String R="http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String A="http://schemas.openxmlformats.org/drawingml/2006/main";
    private static final String PR="http://schemas.openxmlformats.org/package/2006/relationships";
    private static String slide(String text){return "<a:p xmlns:a='"+A+"'><a:r><a:t>"+text+"</a:t></a:r><a:br/><a:r><a:t>Fin</a:t></a:r></a:p>";}
    private static Map<String,String> pptx(){
        Map<String,String> p=new LinkedHashMap<>();
        p.put("ppt/slides/slide1.xml",slide("Primera física"));
        p.put("ppt/slides/slide2.xml",slide("Segunda física"));
        p.put("ppt/slides/orphan.xml",slide("No está en el orden"));
        p.put("ppt/presentation.xml","<p:presentation xmlns:p='"+P+"' xmlns:r='"+R+"'><p:sldIdLst><p:sldId id='257' r:id='B'/><p:sldId id='256' r:id='A'/></p:sldIdLst></p:presentation>");
        p.put("ppt/_rels/presentation.xml.rels","<Relationships xmlns='"+PR+"'><Relationship Id='A' Type='"+R+"/slide' Target='slides/slide1.xml'/><Relationship Id='B' Type='"+R+"/slide' Target='/ppt/slides/slide2.xml'/></Relationships>");
        return p;
    }
    private static InputStream zip(Map<String,String> p)throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream out=new ZipOutputStream(bytes)){
            for(Map.Entry<String,String> e:p.entrySet()){out.putNextEntry(new ZipEntry(e.getKey()));out.write(e.getValue().getBytes(StandardCharsets.UTF_8));out.closeEntry();}
        }return new ByteArrayInputStream(bytes.toByteArray());
    }
    static void order()throws Exception{
        Map<String,String> p=pptx();
        eq(List.of("Segunda física\nFin\n","Primera física\nFin\n"),SlidesPreview.read(zip(p),false));
        p.remove("ppt/presentation.xml");p.remove("ppt/_rels/presentation.xml.rels");
        eq(List.of("Primera física\nFin\n","Segunda física\nFin\n"),SlidesPreview.read(zip(p),false));
    }
    private static void eq(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError("Expected "+a+" got "+b);}
    private static void reject(Map<String,String> p,boolean odp)throws Exception{
        try{SlidesPreview.read(zip(p),odp);throw new AssertionError("Unsafe presentation accepted");}catch(IOException|org.xml.sax.SAXException expected){}
    }
    static void security()throws Exception{
        for(String kind:List.of("external","missing","traversal","duplicate","doctype")){
            Map<String,String> p=pptx();String key="ppt/_rels/presentation.xml.rels", rels=p.get(key);
            switch(kind){
                case "external":p.put(key,rels.replace("Target='/ppt/slides/slide2.xml'","TargetMode='External' Target='https://example.invalid/ppt/slides/slide2.xml'"));break;
                case "missing":p.remove("ppt/slides/slide2.xml");break;
                case "traversal":p.put(key,rels.replace("Target='/ppt/slides/slide2.xml'","Target='slides/../slides/slide2.xml'"));break;
                case "duplicate":p.put(key,rels.replace("Id='B'","Id='A'"));break;
                case "doctype":p.put("ppt/slides/slide1.xml","<!DOCTYPE x [<!ENTITY x SYSTEM 'file:///not-read'>]><x>&x;</x>");break;
            }reject(p,false);
        }
    }
    static void odpWhitespace()throws Exception{
        String xml="<office:document-content xmlns:office='urn:oasis:names:tc:opendocument:xmlns:office:1.0' xmlns:draw='urn:oasis:names:tc:opendocument:xmlns:drawing:1.0' xmlns:text='urn:oasis:names:tc:opendocument:xmlns:text:1.0'>"
            +"<office:body><office:presentation><draw:page><draw:frame><draw:text-box><text:p>Hola<text:s text:c='3'/>Tuluá<text:tab/>A<text:line-break/>B<text:span> &amp; C</text:span></text:p></draw:text-box></draw:frame></draw:page>"
            +"<draw:page><text:p>Segunda</text:p></draw:page><draw:page/></office:presentation></office:body></office:document-content>";
        eq(List.of("Hola   Tuluá\tA\nB & C\n","Segunda\n",""),SlidesPreview.read(zip(Map.of("content.xml",xml)),true));
        reject(Map.of("content.xml",xml.replace("text:c='3'","text:c='100001'")),true);
    }
    public static void main(String[] args)throws Exception{
        order();security();odpWhitespace();System.out.println("PPTX order, inclusion and protection; ODP whitespace, empty slides: OK");
        if(args.length>0)try(InputStream in=new FileInputStream(args[0])){
            List<String> slides=SlidesPreview.read(in,false);System.out.println(slides);
            eq(List.of("Tercera\n","Primera\n","Segunda\n"),slides);
        }
    }
}
