package org.ecopiensa.ecooffice;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.*;

/** Bounded copy-only editor of existing uncomplicated XLSX constant cells. */
public final class XlsxEditor {
    private static final String X = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String PR = "http://schemas.openxmlformats.org/package/2006/relationships";
    private static final long MAX_ZIP = 64L * 1024 * 1024;
    private static final int MAX_XML = 8 * 1024 * 1024, MAX_EDITS = 256;
    public static final class Edit {
        public final String sheet;
        public final int row, column;
        public final String value;
        public final boolean numeric;
        public Edit(String sheet, int row, int column, String value, boolean numeric) {
            this.sheet = Objects.requireNonNull(sheet); this.row = row; this.column = column;
            this.value = Objects.requireNonNull(value); this.numeric = numeric;
        }
    }

    // Copy the exact source with bounded disk/memory and record its fingerprint.
    public static String snapshot(InputStream in, OutputStream out) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        long total = 0;
        byte[] buffer = new byte[8192];
        for (int n; (n = in.read(buffer)) != -1;) {
            if ((total += n) > MAX_ZIP) throw new IOException("Archivo XLSX demasiado grande");
            md.update(buffer, 0, n); out.write(buffer, 0, n);
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte b : md.digest()) { hex.append(Character.forDigit((b >>> 4) & 15, 16)); hex.append(Character.forDigit(b & 15, 16)); }
        return hex.toString();
    }

    private static boolean is(Element e, String ns, String name) { return ns.equals(e.getNamespaceURI()) && name.equals(e.getLocalName()); }
    private static List<Element> elements(Element root) {
        List<Element> values = new ArrayList<>();
        for (Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) if (n instanceof Element) values.add((Element)n);
        return values;
    }
    private static List<Element> children(Element root, String ns, String name) {
        List<Element> values = new ArrayList<>();
        for (Element e : elements(root)) if (is(e, ns, name)) values.add(e);
        return values;
    }
    private static Element child(Element root, String ns, String name) {
        for (Element e : elements(root)) if (is(e, ns, name)) return e;
        return null;
    }
    private static byte[] readPart(ZipFile zip, String name) throws IOException {
        ZipEntry e = zip.getEntry(name);
        if (e == null || e.getSize() > MAX_XML) throw new IOException("Parte XLSX ausente o demasiado grande: "+name);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = zip.getInputStream(e)) {
            byte[] buf = new byte[8192];
            for (int n; (n=in.read(buf))!=-1;) {
                if ((long)out.size()+n>MAX_XML) throw new IOException("XML demasiado grande");
                out.write(buf,0,n);
            }
        }
        return out.toByteArray();
    }
    private static Element xml(ZipFile zip, String name) throws Exception {
        return SpreadsheetPreview.xml(Collections.singletonMap(name, readPart(zip,name)), name);
    }
    private static byte[] serialize(Element root) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Transformer t = TransformerFactory.newInstance().newTransformer();
        t.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        t.setOutputProperty(OutputKeys.INDENT, "no");
        t.transform(new DOMSource(root.getOwnerDocument()), new StreamResult(out));
        if (out.size() > MAX_XML) throw new IOException("XML editado supera el límite");
        return out.toByteArray();
    }
    private static Element create(Element root, String local) {
        String p=root.getPrefix();
        return root.getOwnerDocument().createElementNS(X, p==null || p.isEmpty() ? local : p+":"+local);
    }
    private static String address(int row, int column) {
        if (row<0 || row>=SpreadsheetPreview.MAX_ROWS || column<0 || column>=SpreadsheetPreview.MAX_COLUMNS)
            throw new IllegalArgumentException("Celda fuera de la vista editable");
        return (column<26 ? String.valueOf((char)('A'+column)) : "A"+(char)('A'+column-26))+(row+1);
    }
    private static int[] coords(String s) throws IOException {
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("([A-Z]{1,3})([1-9][0-9]{0,6})").matcher(s);
        if(!m.matches()) throw new IOException("Referencia de celda inválida");
        int col=0;
        for(char ch:m.group(1).toCharArray()) col=26*col+ch-'A'+1;
        int row=Integer.parseInt(m.group(2));
        if(col>16384 || row>1048576) throw new IOException("Referencia fuera de XLSX");
        return new int[]{row-1,col-1};
    }
    private static boolean inRange(String ref, Edit edit) throws IOException {
        String[] ends=ref.split(":",-1);
        if(ends.length<1||ends.length>2) throw new IOException("Rango no compatible");
        int[] a=coords(ends[0]), b=ends.length==2?coords(ends[1]):a;
        return edit.row>=Math.min(a[0],b[0])&&edit.row<=Math.max(a[0],b[0])&&edit.column>=Math.min(a[1],b[1])&&edit.column<=Math.max(a[1],b[1]);
    }
    public static void validateValue(Edit edit) {
        address(edit.row,edit.column);
        if(edit.value.length()>2000) throw new IllegalArgumentException("Máximo 2.000 caracteres por celda");
        for(int i=0;i<edit.value.length();) {
            int c=edit.value.codePointAt(i);
            if(!(c==9||c==10||c==13||(c>=0x20&&c<=0xd7ff)||(c>=0xe000&&c<=0xfffd)||(c>=0x10000&&c<=0x10ffff)))
                throw new IllegalArgumentException("Carácter no válido en XML");
            i+=Character.charCount(c);
        }
        if(edit.numeric) {
            if(!edit.value.matches("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]{1,3})?") || edit.value.length()>128)
                throw new IllegalArgumentException("Número inválido: use punto decimal");
            double d=Double.parseDouble(edit.value);
            if(!Double.isFinite(d)) throw new IllegalArgumentException("Número fuera de rango");
            java.math.BigDecimal decimal = new java.math.BigDecimal(edit.value);
            if(decimal.signum()!=0 && d==0) throw new IllegalArgumentException("Número fuera de rango");
            if(decimal.stripTrailingZeros().precision()>15) throw new IllegalArgumentException("Máximo 15 dígitos significativos; use texto");
        }
    }
    private static void validateZip(ZipFile zip) throws IOException {
        Set<String> names=new HashSet<>(); long total=0;
        Enumeration<? extends ZipEntry> es=zip.entries();
        while(es.hasMoreElements()) {
            ZipEntry e=es.nextElement(); String n=e.getName(), lower=n.toLowerCase(Locale.ROOT);
            if(names.size()>=4096 || !names.add(n) || n.startsWith("/") || n.contains("\\") ||
                    Arrays.asList(n.split("/")).contains("..") || e.getSize()<0 || (total+=e.getSize())>MAX_ZIP)
                throw new IOException("Paquete XLSX no compatible o demasiado grande");
            if(lower.contains("_xmlsignatures/") || lower.endsWith("vbaproject.bin") || lower.startsWith("xl/macrosheets/"))
                throw new IOException("No se editan documentos con macros o firmas digitales");
        }
    }
    private static String path(String target) throws IOException {
        String p=target.startsWith("/")?target.substring(1):"xl/"+target;
        if(!p.matches("xl/worksheets/[A-Za-z0-9_.-]+\\.xml")||p.contains("..")) throw new IOException("Ruta de hoja no compatible");
        return p;
    }

    /** Returns whether a shared-string reference was replaced. All other ZIP parts remain unchanged. */
    private static boolean change(Element root, Element shared, Edit edit) throws Exception {
        if(!is(root,X,"worksheet")) throw new IOException("Hoja inválida");
        for(String blocked:new String[]{"sheetProtection","protectedRanges","tableParts"})
            if(child(root,X,blocked)!=null) throw new IOException("Hoja protegida o con tablas estructuradas: edición deshabilitada");
        Element merges=child(root,X,"mergeCells");
        if(merges!=null) for(Element m:children(merges,X,"mergeCell"))
            if(inRange(m.getAttribute("ref"),edit)) throw new IOException("No se edita una celda combinada");
        Element data=child(root,X,"sheetData");
        if(data==null) throw new IOException("Hoja sin celdas");
        String addr=address(edit.row,edit.column);
        Element target=null;
        for(Element r:children(data,X,"row")) for(Element c:children(r,X,"c")) {
            Element f=child(c,X,"f");
            if(f!=null && f.hasAttribute("ref") && inRange(f.getAttribute("ref"),edit))
                throw new IOException("Celda de rango calculado");
            if(addr.equals(c.getAttribute("r"))) {
                if(target!=null || !Integer.toString(edit.row+1).equals(r.getAttribute("r"))) throw new IOException("Referencia duplicada o ambigua");
                target=c;
            }
        }
        if(target==null) throw new IOException("Solo se editan celdas existentes con referencia explícita: "+addr);
        NamedNodeMap attrs=target.getAttributes();
        for(int i=0;i<attrs.getLength();i++) {
            Node a=attrs.item(i);
            if(a.getNamespaceURI()!=null || !Arrays.asList("r","s","t").contains(a.getNodeName()))
                throw new IOException("Celda con metadatos no compatibles");
        }
        for(Element e:elements(target)) if(!is(e,X,"v")&&!is(e,X,"is"))
            throw new IOException("Celda con fórmula u objeto: no se editó");
        String type=target.getAttribute("t");
        boolean wasShared="s".equals(type);
        if(wasShared) {
            Element v=child(target,X,"v");
            if(v==null||shared==null) throw new IOException("Cadena compartida inválida");
            int idx=Integer.parseInt(v.getTextContent());
            List<Element> si=children(shared,X,"si");
            if(idx<0||idx>=si.size()) throw new IOException("Cadena compartida inválida");
            List<Element> contents=elements(si.get(idx));
            if(contents.size()!=1||!is(contents.get(0),X,"t")) throw new IOException("Texto con formato enriquecido: edición protegida");
        } else if("inlineStr".equals(type)) {
            Element in=child(target,X,"is");
            if(in==null||elements(in).size()!=1||!is(elements(in).get(0),X,"t")) throw new IOException("Texto enriquecido o complejo");
        } else if(!type.isEmpty()&&!"n".equals(type)) throw new IOException("Tipo de celda no compatible");
        while(target.hasChildNodes()) target.removeChild(target.getFirstChild());
        if(edit.numeric) {
            target.setAttribute("t","n");
            Element v=create(target,"v"); v.appendChild(v.getOwnerDocument().createTextNode(edit.value)); target.appendChild(v);
        } else {
            target.setAttribute("t","inlineStr");
            Element in=create(target,"is"), t=create(target,"t");
            t.setAttributeNS("http://www.w3.org/XML/1998/namespace","xml:space","preserve");
            t.appendChild(t.getOwnerDocument().createTextNode(edit.value)); in.appendChild(t); target.appendChild(in);
        }
        return wasShared;
    }

    private static void markRecalculation(Element workbook) {
        Element calc=child(workbook,X,"calcPr");
        if(calc==null) {
            calc=create(workbook,"calcPr");
            Set<String> after=new HashSet<>(Arrays.asList("oleSize","customWorkbookViews","pivotCaches","smartTagPr","smartTagTypes","webPublishing","fileRecoveryPr","webPublishObjects","extLst"));
            Node before=null;
            for(Element e:elements(workbook)) if(X.equals(e.getNamespaceURI())&&after.contains(e.getLocalName())){before=e;break;}
            workbook.insertBefore(calc,before);
        }
        calc.setAttribute("fullCalcOnLoad","1"); calc.setAttribute("forceFullCalc","1");
    }

    // Write only after all edits validate. The caller stages the result privately before SAF export.
    public static void write(File source, OutputStream output, List<Edit> edits) throws Exception {
        if(edits.isEmpty()||edits.size()>MAX_EDITS||source.length()>MAX_ZIP) throw new IOException("Número de cambios o tamaño inválido");
        Set<String> unique=new HashSet<>();
        for(Edit edit:edits) { validateValue(edit); if(!unique.add(edit.sheet+"\n"+address(edit.row,edit.column)))throw new IOException("Celda repetida"); }
        try(ZipFile zip=new ZipFile(source)) {
            validateZip(zip);
            Element workbook=xml(zip,"xl/workbook.xml"), rels=xml(zip,"xl/_rels/workbook.xml.rels");
            if(!is(workbook,X,"workbook")||!is(rels,PR,"Relationships"))throw new IOException("XLSX inválido");
            Map<String,String> targets=new HashMap<>();
            for(Element rel:children(rels,PR,"Relationship")) {
                if((R+"/worksheet").equals(rel.getAttribute("Type"))&&!"External".equalsIgnoreCase(rel.getAttribute("TargetMode"))) {
                    if(targets.put(rel.getAttribute("Id"),rel.getAttribute("Target"))!=null)throw new IOException("Relaciones duplicadas");
                }
            }
            Map<String,String> sheets=new HashMap<>();
            Set<String> sheetPaths=new HashSet<>();
            Element list=child(workbook,X,"sheets");
            if(list==null)throw new IOException("Libro sin hojas");
            for(Element s:children(list,X,"sheet")) {
                String target=targets.get(s.getAttributeNS(R,"id"));
                if(target!=null) {
                    String part=path(target);
                    if(!sheetPaths.add(part)||sheets.put(s.getAttribute("name"),part)!=null)throw new IOException("Hoja duplicada o ambigua");
                }
            }
            Element shared=zip.getEntry("xl/sharedStrings.xml")==null?null:xml(zip,"xl/sharedStrings.xml");
            Map<String,List<Edit>> grouped=new LinkedHashMap<>();
            for(Edit e:edits) {
                String part=sheets.get(e.sheet);
                if(part==null)throw new IOException("Hoja no encontrada: "+e.sheet);
                grouped.computeIfAbsent(part,k->new ArrayList<>()).add(e);
            }
            Map<String,byte[]> changed=new LinkedHashMap<>();
            boolean sharedChanged=false;
            long changedBytes=0;
            for(Map.Entry<String,List<Edit>> group:grouped.entrySet()) {
                Element worksheet=xml(zip,group.getKey());
                for(Edit e:group.getValue()) {
                    try { sharedChanged|=change(worksheet,shared,e); }
                    catch(Exception failure) { throw new IOException(e.sheet+" "+address(e.row,e.column)+": "+failure.getMessage(),failure); }
                }
                byte[] bytes=serialize(worksheet);
                if((changedBytes+=bytes.length)>24L*1024*1024)throw new IOException("Cambios XML demasiado grandes");
                changed.put(group.getKey(),bytes);
            }
            if(sharedChanged) {
                // The optional count would otherwise be stale; keep the string table and indices intact.
                shared.removeAttribute("count");
                changed.put("xl/sharedStrings.xml",serialize(shared));
            }
            markRecalculation(workbook);
            changed.put("xl/workbook.xml",serialize(workbook));
            try(ZipOutputStream out=new ZipOutputStream(output)) {
                byte[] buf=new byte[8192]; long actual=0;
                Enumeration<? extends ZipEntry> es=zip.entries();
                while(es.hasMoreElements()) {
                    ZipEntry old=es.nextElement(), entry=new ZipEntry(old.getName());
                    if(old.getTime()!=-1)entry.setTime(old.getTime());
                    out.putNextEntry(entry);
                    byte[] replacement=changed.get(old.getName());
                    if(replacement!=null) { actual+=replacement.length; if(actual>MAX_ZIP)throw new IOException("Copia demasiado grande"); out.write(replacement); }
                    else try(InputStream in=zip.getInputStream(old)) {
                        for(int n;(n=in.read(buf))!=-1;) {
                            if((actual+=n)>MAX_ZIP)throw new IOException("Copia demasiado grande");
                            out.write(buf,0,n);
                        }
                    }
                    out.closeEntry();
                }
            }
        }
    }
}
