package org.ecopiensa.ecooffice;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/** Bounded, offline textual preview in document order. Never resolves external relationships. */
public final class SlidesPreview {
    private static final String P="http://schemas.openxmlformats.org/presentationml/2006/main";
    private static final String R="http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String A="http://schemas.openxmlformats.org/drawingml/2006/main";
    private static final String PR="http://schemas.openxmlformats.org/package/2006/relationships";
    private static final String O="urn:oasis:names:tc:opendocument:xmlns:office:1.0";
    private static final String D="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0";
    private static final String T="urn:oasis:names:tc:opendocument:xmlns:text:1.0";
    private static final String PRESENTATION="ppt/presentation.xml";
    private static final String RELS="ppt/_rels/presentation.xml.rels";
    private static final Pattern SLIDE=Pattern.compile("ppt/slides/[A-Za-z0-9_.-]+\\.xml");
    private static final Pattern NUMBERED=Pattern.compile("ppt/slides/slide([1-9][0-9]*)\\.xml");
    private static final int MAX_SLIDES=200, MAX_TEXT=100000, MAX_PART=8*1024*1024;
    private static final long MAX_ZIP=64L*1024*1024;
    private SlidesPreview(){}

    private static void require(boolean condition,String message)throws IOException{if(!condition)throw new IOException(message);}
    private static boolean is(Element e,String ns,String name){return ns.equals(e.getNamespaceURI())&&name.equals(e.getLocalName());}
    private static List<Element> children(Element e){
        List<Element> out=new ArrayList<>();
        for(Node n=e.getFirstChild();n!=null;n=n.getNextSibling())if(n instanceof Element)out.add((Element)n);
        return out;
    }
    private static void parse(byte[] xml,DefaultHandler handler)throws Exception{
        String ascii=new String(xml,StandardCharsets.ISO_8859_1).replace(String.valueOf((char)0),"").toUpperCase(Locale.ROOT);
        require(!ascii.contains("<!DOCTYPE")&&!ascii.contains("<!ENTITY"),"DTD y entidades no permitidas");
        SAXParserFactory f=SAXParserFactory.newInstance();f.setNamespaceAware(true);
        for(String feature:new String[]{"http://xml.org/sax/features/external-general-entities","http://xml.org/sax/features/external-parameter-entities","http://apache.org/xml/features/disallow-doctype-decl"}){
            try{f.setFeature(feature,feature.endsWith("disallow-doctype-decl"));}catch(javax.xml.parsers.ParserConfigurationException|SAXNotRecognizedException|SAXNotSupportedException ignored){}
        }
        XMLReader reader=f.newSAXParser().getXMLReader();
        reader.setEntityResolver((publicId,systemId)->{throw new SAXException("Resolución externa prohibida");});
        reader.setContentHandler(handler);reader.setErrorHandler(handler);
        reader.parse(new InputSource(new ByteArrayInputStream(xml)));
    }
    private static class TextCapture extends DefaultHandler{
        final boolean odp;final List<String> pages=new ArrayList<>();
        StringBuilder text=new StringBuilder();int depth, pageDepth, paragraphDepth, capture, presentationDepth;
        TextCapture(boolean odp){this.odp=odp;}
        void append(String value)throws SAXException{
            if(text.length()+value.length()>MAX_TEXT)throw new SAXException("Texto de diapositiva demasiado largo");
            text.append(value);
        }
        void store()throws SAXException{
            if(pages.size()>=MAX_SLIDES)throw new SAXException("Demasiadas diapositivas");
            pages.add(text.toString());text=new StringBuilder();
        }
        @Override public void startElement(String uri,String name,String q,Attributes attrs)throws SAXException{
            if(++depth>128)throw new SAXException("XML demasiado profundo");
            if(odp){
                if(O.equals(uri)&&"presentation".equals(name))presentationDepth=depth;
                if(D.equals(uri)&&"page".equals(name)&&pageDepth==0&&presentationDepth!=0){pageDepth=depth;return;}
                if(pageDepth==0||!T.equals(uri))return;
                if("p".equals(name)||"h".equals(name)){if(paragraphDepth==0)paragraphDepth=depth;capture++;}
                else if(capture>0&&"s".equals(name)){
                    String n=attrs.getValue(T,"c");int count=1;
                    if(n!=null)try{count=Integer.parseInt(n);}catch(NumberFormatException e){throw new SAXException("Espacio ODP inválido");}
                    if(count<1||count>MAX_TEXT-text.length())throw new SAXException("Espacio ODP demasiado largo");
                    for(int i=0;i<count;i++)text.append(' ');
                }else if(capture>0&&"tab".equals(name))append("\t");
                else if(capture>0&&"line-break".equals(name))append("\n");
            }else if(A.equals(uri)){
                if("t".equals(name))capture++;
                else if("br".equals(name))append("\n");
            }
        }
        @Override public void characters(char[] ch,int start,int length)throws SAXException{if(capture>0)append(new String(ch,start,length));}
        @Override public void endElement(String uri,String name,String q)throws SAXException{
            if(odp){
                if(pageDepth!=0&&T.equals(uri)&&("p".equals(name)||"h".equals(name))&&capture>0){
                    capture--;append("\n");if(paragraphDepth==depth)paragraphDepth=0;
                }
                if(pageDepth==depth){store();pageDepth=0;capture=0;paragraphDepth=0;}
                if(presentationDepth==depth)presentationDepth=0;
            }else if(A.equals(uri)){
                if("t".equals(name)&&capture>0)capture--;
                if("p".equals(name))append("\n");
            }
            depth--;
        }
        @Override public void endDocument()throws SAXException{if(!odp)store();}
    }

    private static List<String> inOrder(Map<String,String> slides,Map<String,byte[]> metadata)throws Exception{
        if(!metadata.containsKey(PRESENTATION)){
            // Retain the previous preview for incomplete packages containing numbered slide parts.
            TreeMap<Integer,String> fallback=new TreeMap<>();
            for(Map.Entry<String,String> e:slides.entrySet()){
                Matcher m=NUMBERED.matcher(e.getKey());
                if(m.matches()){
                    int index;try{index=Integer.parseInt(m.group(1));}catch(NumberFormatException bad){throw new IOException("Índice de diapositiva inválido");}
                    require(fallback.put(index,e.getValue())==null,"Índice de diapositiva repetido");
                }
            }
            return new ArrayList<>(fallback.values());
        }
        Element p=SpreadsheetPreview.xml(metadata,PRESENTATION), relationships=SpreadsheetPreview.xml(metadata,RELS);
        require(is(p,P,"presentation")&&is(relationships,PR,"Relationships"),"Presentación o relaciones inválidas");
        Map<String,Element> byId=new HashMap<>();
        for(Element rel:children(relationships)){
            if(!is(rel,PR,"Relationship"))continue;
            String id=rel.getAttribute("Id");
            require(!id.isEmpty()&&byId.put(id,rel)==null,"Identificador de relación repetido");
        }
        List<String> result=new ArrayList<>();Set<String> used=new HashSet<>();Element list=null;
        for(Element e:children(p))if(is(e,P,"sldIdLst")){require(list==null,"Lista de diapositivas duplicada");list=e;}
        if(list==null)return result;
        for(Element e:children(list)){
            if(!is(e,P,"sldId"))continue;
            require(result.size()<MAX_SLIDES,"Demasiadas diapositivas");
            Element rel=byId.get(e.getAttributeNS(R,"id"));
            require(rel!=null&& (R+"/slide").equals(rel.getAttribute("Type")),"Relación de diapositiva inválida");
            String mode=rel.getAttribute("TargetMode"), target=rel.getAttribute("Target");
            require(mode.isEmpty()||"Internal".equals(mode),"Diapositiva externa no permitida");
            String path=target.startsWith("/")?target.substring(1):"ppt/"+target;
            require(SLIDE.matcher(path).matches()&&!path.contains("..")&&slides.containsKey(path)&&used.add(path),"Ruta de diapositiva ausente, insegura o repetida");
            result.add(slides.get(path));
        }
        return result;
    }

    public static List<String> read(InputStream input,boolean odp)throws Exception{
        Map<String,String> slides=new LinkedHashMap<>();Map<String,byte[]> metadata=new HashMap<>();List<String> odpPages=null;
        long total=0;Set<String> seen=new HashSet<>();
        try(ZipInputStream zip=new ZipInputStream(input)){
            byte[] buf=new byte[8192];
            for(ZipEntry entry;(entry=zip.getNextEntry())!=null;){
                String name=entry.getName();require(seen.size()<4096&&seen.add(name),"Demasiadas entradas ZIP o parte duplicada");
                boolean slide=odp?"content.xml".equals(name):SLIDE.matcher(name).matches();
                boolean meta=!odp&&(PRESENTATION.equals(name)||RELS.equals(name));
                ByteArrayOutputStream data=new ByteArrayOutputStream();
                for(int n;(n=zip.read(buf))!=-1;){
                    require((total+=n)<=MAX_ZIP,"Presentación demasiado grande");
                    if(slide||meta){require(data.size()+n<=MAX_PART,"XML demasiado grande");data.write(buf,0,n);}
                }
                if(meta)metadata.put(name,data.toByteArray());
                else if(slide){
                    TextCapture handler=new TextCapture(odp);parse(data.toByteArray(),handler);
                    if(odp)odpPages=handler.pages;
                    else{require(slides.size()<MAX_SLIDES,"Demasiadas diapositivas");slides.put(name,handler.pages.get(0));}
                }
            }
        }
        List<String> result=odp?odpPages:inOrder(slides,metadata);
        require(result!=null&&!result.isEmpty(),"No se encontraron diapositivas");return result;
    }
}
