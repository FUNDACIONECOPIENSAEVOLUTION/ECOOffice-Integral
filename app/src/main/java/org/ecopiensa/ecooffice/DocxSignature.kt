package org.ecopiensa.ecooffice

import java.io.InputStream
import java.io.OutputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import java.util.UUID
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import org.w3c.dom.Document

internal object DocxSignature {
 private const val W="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
 private const val REL="http://schemas.openxmlformats.org/package/2006/relationships"
 private const val CT="http://schemas.openxmlformats.org/package/2006/content-types"
 fun write(input:InputStream,output:OutputStream,png:ByteArray,x:Float,y:Float,width:Float,aspect:Float,pageW:Int,pageH:Int,behind:Boolean=false){
    require(png.size in 1..8_000_000)
    val b=placement(pageW,pageH,aspect,x,y,width)
    val parts=linkedMapOf<String,ByteArray>();var total=0L
    ZipInputStream(input).use{z->
        val buf=ByteArray(8192)
        while(true){val e=z.nextEntry?:break;require(parts.size<4096 && e.name !in parts);val out=ByteArrayOutputStream()
            while(true){val n=z.read(buf);if(n<0)break;total+=n;require(total<=64L*1024*1024);out.write(buf,0,n)}
            parts[e.name]=out.toByteArray()
        }
    }
    val f=DocumentBuilderFactory.newInstance().apply{
        isNamespaceAware=true
        setFeature("http://apache.org/xml/features/disallow-doctype-decl",true)
        setFeature("http://xml.org/sax/features/external-general-entities",false)
        setFeature("http://xml.org/sax/features/external-parameter-entities",false)
    }
    fun parse(bytes:ByteArray):Document=f.newDocumentBuilder().parse(bytes.inputStream())
    fun xml(path:String)=parse(parts[path]?:error("Falta "+path))
    fun save(path:String,d:Document){val o=ByteArrayOutputStream();TransformerFactory.newInstance().newTransformer().transform(DOMSource(d),StreamResult(o));parts[path]=o.toByteArray()}
    val document=xml("word/document.xml")
    val body=document.getElementsByTagNameNS(W,"body").item(0)?:error("DOCX sin cuerpo")
    val paragraphs=body.childNodes
    val first=(0 until paragraphs.length).map{paragraphs.item(it)}.firstOrNull{it.namespaceURI==W && it.localName=="p"}?:error("DOCX sin párrafo principal")
    val relPath="word/_rels/document.xml.rels"
    val rel=parts[relPath]?.let{parse(it)}?:parse("""<Relationships xmlns="$REL"/>""".toByteArray())
    val id="rIdEco"+UUID.randomUUID().toString().replace("-","")
    val file="eco-signature-"+id+".png"
    val rr=rel.createElementNS(REL,"Relationship").apply{setAttribute("Id",id);setAttribute("Type","http://schemas.openxmlformats.org/officeDocument/2006/relationships/image");setAttribute("Target","media/"+file)}
    rel.documentElement.appendChild(rr);save(relPath,rel)
    val types=xml("[Content_Types].xml")
    val defs=types.getElementsByTagNameNS(CT,"Default")
    if((0 until defs.length).none{(defs.item(it) as org.w3c.dom.Element).getAttribute("Extension").equals("png",true)}){
       types.documentElement.appendChild(types.createElementNS(CT,"Default").apply{setAttribute("Extension","png");setAttribute("ContentType","image/png")})
       save("[Content_Types].xml",types)
    }
    val wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
    val ids=document.getElementsByTagNameNS(wp,"docPr")
    val docId=(0 until ids.length).mapNotNull{(ids.item(it) as org.w3c.dom.Element).getAttribute("id").toLongOrNull()}.maxOrNull()?.plus(1)?:1
    require(docId in 1..4294967295L)
    val cx=b[2];val cy=b[3];val px=b[0];val py=b[1]
    val drawing=parse("""<w:r xmlns:w="$W" xmlns:wp="$wp" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><w:drawing><wp:anchor distT="0" distB="0" distL="0" distR="0" simplePos="0" relativeHeight="251658240" behindDoc="${if(behind)1 else 0}" locked="0" layoutInCell="1" allowOverlap="1"><wp:simplePos x="0" y="0"/><wp:positionH relativeFrom="page"><wp:posOffset>$px</wp:posOffset></wp:positionH><wp:positionV relativeFrom="page"><wp:posOffset>$py</wp:posOffset></wp:positionV><wp:extent cx="$cx" cy="$cy"/><wp:effectExtent l="0" t="0" r="0" b="0"/><wp:wrapNone/><wp:docPr id="$docId" name="EcoOffice firma"/><wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect="1"/></wp:cNvGraphicFramePr><a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:nvPicPr><pic:cNvPr id="0" name="$file"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="$id"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:anchor></w:drawing></w:r>""".toByteArray())
    first.appendChild(document.importNode(drawing.documentElement,true))
    save("word/document.xml",document);parts["word/media/"+file]=png
    ZipOutputStream(output).use{z->parts.forEach{(name,bytes)->z.putNextEntry(ZipEntry(name));z.write(bytes);z.closeEntry()}}
 }
 internal fun placement(pw:Int,ph:Int,aspect:Float,x:Float,y:Float,width:Float):LongArray{
    require(pw in 3000..40000 && ph in 3000..40000 && aspect.isFinite() && aspect>0 && x in 0f..1f && y in 0f..1f && width in .05f..0.9f)
    val w=minOf(pw*width,ph*.9f*aspect);val h=w/aspect
    return longArrayOf(((pw-w)*x*635).toLong(),((ph-h)*y*635).toLong(),(w*635).toLong().coerceAtLeast(1),(h*635).toLong().coerceAtLeast(1))
 }
}
