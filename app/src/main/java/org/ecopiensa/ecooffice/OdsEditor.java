package org.ecopiensa.ecooffice;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.w3c.dom.*;

/** ODF spreadsheet copy editor for existing simple, non-repeated constant cells. */
public final class OdsEditor {
    private static final String O="urn:oasis:names:tc:opendocument:xmlns:office:1.0";
    private static final String T="urn:oasis:names:tc:opendocument:xmlns:table:1.0";
    private static final String TX="urn:oasis:names:tc:opendocument:xmlns:text:1.0";
    private static final String MANIFEST="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0";
    private static final String MIME="application/vnd.oasis.opendocument.spreadsheet";
    private static final long MAX_ZIP=64L*1024*1024;

    private static boolean is(Element e,String ns,String local){return ns.equals(e.getNamespaceURI())&&local.equals(e.getLocalName());}
    private static List<Element> elements(Element e){
        List<Element> out=new ArrayList<>();
        for(Node n=e.getFirstChild();n!=null;n=n.getNextSibling())if(n instanceof Element)out.add((Element)n);
        return out;
    }
    private static Element child(Element e,String ns,String local){
        for(Element n:elements(e))if(is(n,ns,local))return n;return null;
    }
    private static long repeat(Element e,String name)throws IOException{
        String value=e.getAttributeNS(T,name);
        if(value.isEmpty())return 1;
        try{long n=Long.parseLong(value);if(n<1||n>Integer.MAX_VALUE)throw new NumberFormatException();return n;}
        catch(NumberFormatException ex){throw new IOException("Repetición ODS inválida");}
    }
    private static Element create(Element e,String ns,String prefix,String local){
        String p=e.lookupPrefix(ns);
        return e.getOwnerDocument().createElementNS(ns,(p==null||p.isEmpty()?prefix:p)+":"+local);
    }
    private static void set(Element e,String ns,String prefix,String local,String value) {
        String p=e.lookupPrefix(ns); e.setAttributeNS(ns,(p==null||p.isEmpty()?prefix:p)+":"+local,value);
    }
    private static Element findRow(Element node,int index,long[] position,int depth)throws IOException{
        if(depth>30)throw new IOException("Agrupación ODS demasiado profunda");
        for(Element row:elements(node)){
            if(is(row,T,"table-row-group")||is(row,T,"table-header-rows")||is(row,T,"table-rows")){
                Element found=findRow(row,index,position,depth+1);if(found!=null)return found;
            }else if(is(row,T,"table-row")){
                long count=repeat(row,"number-rows-repeated");
                if(index>=position[0]&&index<position[0]+count){
                    if(count!=1)throw new IOException("Fila repetida: edición protegida");
                    return row;
                }
                position[0]=Math.min(position[0]+count,Integer.MAX_VALUE);
            }
            if(position[0]>index)return null;
        }
        return null;
    }
    private static Element findCell(Element row,int col)throws IOException{
        long offset=0;
        for(Element cell:elements(row)){
            if(!is(cell,T,"table-cell")&&!is(cell,T,"covered-table-cell"))continue;
            long count=repeat(cell,"number-columns-repeated");
            if(col>=offset&&col<offset+count){
                if(count!=1||!is(cell,T,"table-cell"))throw new IOException("Celda repetida o cubierta: edición protegida");
                return cell;
            }
            offset+=count;
            if(offset>col)return null;
        }
        return null;
    }
    private static void plainParagraph(Element p)throws IOException{
        if(!is(p,TX,"p"))throw new IOException("Contenido complejo");
        for(Element e:elements(p))
            if(!is(e,TX,"s")&&!is(e,TX,"tab")&&!is(e,TX,"line-break"))throw new IOException("Texto enriquecido u objeto: edición protegida");
    }
    private static void text(Element p,String value){
        while(p.hasChildNodes())p.removeChild(p.getFirstChild());
        Document doc=p.getOwnerDocument();
        for(int i=0;i<value.length();){
            char c=value.charAt(i);
            if(c==' '){
                int start=i;while(i<value.length()&&value.charAt(i)==' ')i++;
                Element s=create(p,TX,"text","s");if(i-start>1)set(s,TX,"text","c",Integer.toString(i-start));p.appendChild(s);
            }else if(c=='\t'||c=='\n'||c=='\r'){
                if(c=='\r'&&i+1<value.length()&&value.charAt(i+1)=='\n')i++;
                p.appendChild(create(p,TX,"text",c=='\t'?"tab":"line-break"));i++;
            }else{
                int start=i;while(i<value.length()&&" \t\n\r".indexOf(value.charAt(i))<0)i++;
                p.appendChild(doc.createTextNode(value.substring(start,i)));
            }
        }
    }
    private static void change(Element sheet,XlsxEditor.Edit edit)throws Exception{
        if("true".equalsIgnoreCase(sheet.getAttributeNS(T,"protected"))||sheet.hasAttributeNS(T,"protection-key"))
            throw new IOException("Hoja protegida");
        Element row=findRow(sheet,edit.row,new long[]{0},0);
        if(row==null)throw new IOException("Fila no existente");
        Element cell=findCell(row,edit.column);
        if(cell==null)throw new IOException("Celda no existente");
        for(String attr:new String[]{"formula","number-columns-spanned","number-rows-spanned","number-matrix-columns-spanned","number-matrix-rows-spanned","content-validation-name","protected"})
            if(cell.hasAttributeNS(T,attr))throw new IOException("Celda con fórmula, combinación, validación o protección");
        String kind=cell.getAttributeNS(O,"value-type");
        if(!kind.isEmpty()&&!"string".equals(kind)&&!"float".equals(kind))throw new IOException("Tipo ODS no compatible");
        List<Element> contents=elements(cell);
        if(contents.size()>1)throw new IOException("Celda con contenido complejo");
        Element p;
        if(contents.isEmpty()){p=create(cell,TX,"text","p");cell.appendChild(p);}
        else {p=contents.get(0);plainParagraph(p);}
        for(String attr:new String[]{"value","string-value","date-value","time-value","boolean-value","currency"})
            cell.removeAttributeNS(O,attr);
        // LibreOffice sometimes stores a second cached type in the calcext namespace.
        cell.removeAttributeNS("urn:org:documentfoundation:names:experimental:calc:xmlns:calcext:1.0","value-type");
        set(cell,O,"office","value-type",edit.numeric?"float":"string");
        if(edit.numeric)set(cell,O,"office","value",edit.value);
        text(p,edit.value);
    }

    public static void write(File source,OutputStream output,List<XlsxEditor.Edit> edits)throws Exception{
        if(edits.isEmpty()||edits.size()>256||source.length()>MAX_ZIP)throw new IOException("Número de cambios o tamaño inválido");
        Set<String> unique=new HashSet<>();
        for(XlsxEditor.Edit e:edits){
            XlsxEditor.validateValue(e);
            if(!unique.add(e.sheet+"\n"+e.row+":"+e.column))throw new IOException("Celda repetida");
        }
        try(ZipFile zip=new ZipFile(source)){
            XlsxEditor.validateZip(zip);
            Enumeration<? extends ZipEntry> check=zip.entries();
            while(check.hasMoreElements()){
                String n=check.nextElement().getName().toLowerCase(Locale.ROOT);
                if(n.startsWith("basic/")||n.startsWith("scripts/")||n.startsWith("meta-inf/")&&n.contains("signature"))
                    throw new IOException("Paquetes ODS con macros o firmas: edición protegida");
            }
            byte[] mimetype=XlsxEditor.readPart(zip,"mimetype");
            if(!MIME.equals(new String(mimetype,StandardCharsets.US_ASCII)))throw new IOException("No es un libro ODS");
            Element manifest=XlsxEditor.xml(zip,"META-INF/manifest.xml");
            if(!is(manifest,MANIFEST,"manifest")||manifest.getElementsByTagNameNS(MANIFEST,"encryption-data").getLength()!=0)
                throw new IOException("Paquete ODS cifrado o manifiesto inválido");
            Element root=XlsxEditor.xml(zip,"content.xml");
            Element body=child(root,O,"body"), spreadsheet=body==null?null:child(body,O,"spreadsheet");
            if(spreadsheet==null)throw new IOException("ODS inválido");
            if("true".equalsIgnoreCase(spreadsheet.getAttributeNS(T,"structure-protected"))||spreadsheet.hasAttributeNS(T,"protection-key"))throw new IOException("Libro protegido");
            Map<String,Element> sheets=new LinkedHashMap<>();
            for(Element e:elements(spreadsheet))if(is(e,T,"table")){
                if(sheets.put(e.getAttributeNS(T,"name"),e)!=null)throw new IOException("Nombre de hoja duplicado");
            }
            Set<Element> checkedSheets=new HashSet<>();
            for(XlsxEditor.Edit e:edits){
                Element sheet=sheets.get(e.sheet);if(sheet==null)throw new IOException("Hoja no encontrada");
                if(checkedSheets.add(sheet)){
                    NodeList cells=sheet.getElementsByTagNameNS(T,"table-cell");
                    for(int i=0;i<cells.getLength();i++){
                        Element cell=(Element)cells.item(i);
                        if(cell.hasAttributeNS(T,"number-matrix-columns-spanned")||cell.hasAttributeNS(T,"number-matrix-rows-spanned"))
                            throw new IOException("Hoja con fórmulas matriciales: edición protegida");
                    }
                }
                try{change(sheet,e);}catch(Exception failure){throw new IOException(e.sheet+" fila "+(e.row+1)+", columna "+(e.column+1)+": "+failure.getMessage(),failure);}
            }
            byte[] changed=XlsxEditor.serialize(root);
            try(ZipOutputStream out=new ZipOutputStream(output)){
                // ODF packaging: first entry is an uncompressed mimetype with no extra data.
                ZipEntry mime=new ZipEntry("mimetype");mime.setMethod(ZipEntry.STORED);mime.setTime(946684800000L);mime.setSize(mimetype.length);
                CRC32 crc=new CRC32();crc.update(mimetype);mime.setCrc(crc.getValue());
                out.putNextEntry(mime);out.write(mimetype);out.closeEntry();
                long total=mimetype.length;byte[] buf=new byte[8192];Enumeration<? extends ZipEntry> es=zip.entries();
                while(es.hasMoreElements()){
                    ZipEntry old=es.nextElement();if("mimetype".equals(old.getName()))continue;
                    ZipEntry entry=new ZipEntry(old.getName());if(old.getTime()!=-1)entry.setTime(old.getTime());
                    out.putNextEntry(entry);
                    if("content.xml".equals(old.getName())){
                        if((total+=changed.length)>MAX_ZIP)throw new IOException("Copia demasiado grande");
                        out.write(changed);
                    }else try(InputStream in=zip.getInputStream(old)){
                        for(int n;(n=in.read(buf))!=-1;){if((total+=n)>MAX_ZIP)throw new IOException("Copia demasiado grande");out.write(buf,0,n);}
                    }
                    out.closeEntry();
                }
            }
        }
    }
}
