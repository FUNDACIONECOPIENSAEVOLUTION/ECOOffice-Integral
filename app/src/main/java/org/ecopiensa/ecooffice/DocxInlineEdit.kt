package org.ecopiensa.ecooffice
import java.io.*
import java.util.zip.*
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import org.w3c.dom.Element

internal object DocxInlineEdit {
 private const val W="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
 // Only simple, uniformly styled direct text paragraphs are editable in this fallback.
 fun eligible(p:WordParagraph):Boolean = p.pictures.isEmpty() && p.runs.isNotEmpty() &&
   p.runs.all{it.text.none{c->c=='\n'||c=='\t'}} &&
   p.runs.map{it.copy(text="")}.distinct().size==1
 fun write(input:InputStream,output:OutputStream,changes:Map<Int,String>){
    require(changes.size<=5000&&changes.values.sumOf{it.length}<=500000)
    val parts=linkedMapOf<String,ByteArray>();var total=0L
    ZipInputStream(input).use{z->
        val buf=ByteArray(8192)
        while(true){val e=z.nextEntry?:break;require(parts.size<4096&&e.name !in parts);val out=ByteArrayOutputStream()
            while(true){val n=z.read(buf);if(n<0)break;total+=n;require(total<=64L*1024*1024);out.write(buf,0,n)}
            parts[e.name]=out.toByteArray()
        }
    }
    val doc=parseOfficeXml(parts["word/document.xml"]?:error("DOCX inválido"))
    val body=doc.getElementsByTagNameNS(W,"body").item(0) as? Element?:error("Sin cuerpo")
    val paragraphs=body.getElementsByTagNameNS(W,"p")
    fun elements(e:Element)= (0 until e.childNodes.length).mapNotNull{e.childNodes.item(it) as? Element}
    for((index,text) in changes){
        require(index in 0 until paragraphs.length&&text.none{it=='\n'||it=='\r'||it=='\t'})
        val p=paragraphs.item(index) as Element
        val children=elements(p)
        require(children.all{it.namespaceURI==W&&it.localName in setOf("pPr","r")}){"Párrafo complejo: no se modificó"}
        val runs=children.filter{it.localName=="r"}
        require(runs.isNotEmpty()&&runs.all{r->elements(r).all{it.namespaceURI==W&&it.localName in setOf("rPr","t")}}){"Párrafo con campos u objetos: no se modificó"}
        val nodes=runs.flatMap{r->elements(r).filter{it.localName=="t"}}
        require(nodes.isNotEmpty())
        val props=runs.map{r->elements(r).firstOrNull{it.localName=="rPr"}}
        require(props.all{q->if(props.first()==null)q==null else q!=null&&props.first()!!.isEqualNode(q)}){"Estilos mixtos: edición protegida"}
        nodes.first().textContent=text
        nodes.first().setAttributeNS("http://www.w3.org/XML/1998/namespace","xml:space","preserve")
        nodes.drop(1).forEach{it.textContent=""}
    }
    val out=ByteArrayOutputStream()
    TransformerFactory.newInstance().newTransformer().transform(DOMSource(doc),StreamResult(out))
    parts["word/document.xml"]=out.toByteArray()
    ZipOutputStream(output).use{z->parts.forEach{(name,bytes)->z.putNextEntry(ZipEntry(name));z.write(bytes);z.closeEntry()}}
 }
}
