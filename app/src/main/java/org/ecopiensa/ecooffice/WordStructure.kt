package org.ecopiensa.ecooffice

import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

private const val W="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
private const val A="http://schemas.openxmlformats.org/drawingml/2006/main"
private const val R="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
private const val REL="http://schemas.openxmlformats.org/package/2006/relationships"
internal data class WordRun(val text:String,val bold:Boolean=false,val italic:Boolean=false,val halfPoints:Int?=null,val color:String?=null,val font:String?=null)
internal data class WordParagraph(val runs:List<WordRun>,val align:String,val pictures:List<String>,val breakBefore:Boolean,val pictureWidths:List<Long?> = emptyList(),val before:Int=0,val after:Int=0)
internal data class WordStructure(val body:List<WordParagraph>,val header:List<WordParagraph>,val footer:List<WordParagraph>,val media:Map<String,ByteArray>,val width:Int,val height:Int,val margins:List<Int>)
private fun Element.children(ns:String,name:String):List<Element> = (0 until childNodes.length).mapNotNull{childNodes.item(it) as? Element}.filter{it.namespaceURI==ns && it.localName==name}
private fun Element.first(ns:String,name:String)=children(ns,name).firstOrNull()
private fun Element.desc(ns:String,name:String):List<Element> {val n=getElementsByTagNameNS(ns,name);return (0 until n.length).map{n.item(it) as Element}}
private fun Element.w(name:String)=getAttributeNS(W,name)
internal fun readWordStructure(input:InputStream):WordStructure {
    val parts=mutableMapOf<String,ByteArray>();var total=0L;var count=0
    ZipInputStream(input).use { z ->
        val buf=ByteArray(8192)
        while(true){
            val e=z.nextEntry ?: break
            require(++count<=4096){"Demasiadas entradas"}
            val keep=e.name.startsWith("word/") && (e.name.endsWith(".xml")||e.name.endsWith(".rels")||e.name.startsWith("word/media/"))
            val out=ByteArrayOutputStream()
            while(true){val n=z.read(buf);if(n<0)break;total+=n;require(total<=64L*1024*1024){"Documento demasiado grande"};if(keep){require(out.size()+n<=16*1024*1024);out.write(buf,0,n)}}
            if(keep){require(e.name !in parts);parts[e.name]=out.toByteArray()}
        }
    }
    fun xml(path:String):Element?=parts[path]?.let{parseOfficeXml(it).documentElement}
    fun rels(path:String):Map<String,String>{
        val file=path.substringAfterLast('/')
        val dir=path.substringBeforeLast('/')
        return xml("$dir/_rels/$file.rels")?.desc(REL,"Relationship").orEmpty().mapNotNull{e->
            val target=e.getAttribute("Target")
            if(e.getAttribute("TargetMode")=="External" || target.contains("..") || target.contains(':')) null
            else e.getAttribute("Id") to (if(target.startsWith('/')) target.trimStart('/') else "$dir/$target")
        }.toMap()
    }
    val stylesRoot=xml("word/styles.xml")
    val styles=stylesRoot?.desc(W,"style").orEmpty().associateBy{it.w("styleId")}
    val defaults=stylesRoot?.desc(W,"docDefaults")?.firstOrNull()
    fun styleChain(id:String):List<Element>{
        val result=mutableListOf<Element>();val visited=mutableSetOf<String>();var key=id
        while(key.isNotBlank()&&visited.add(key)&&result.size<32){val style=styles[key]?:break;result.add(style);key=style.first(W,"basedOn")?.w("val").orEmpty()}
        return result
    }
    fun paragraphs(root:Element?,path:String):List<WordParagraph>{
        val rel=rels(path)
        return root?.desc(W,"p").orEmpty().take(5000).map{p->
            val pp=p.first(W,"pPr")
            val pStyle=pp?.first(W,"pStyle")?.w("val")?:styles.values.firstOrNull{it.w("type")=="paragraph"&&it.w("default")=="1"}?.w("styleId").orEmpty()
            val chain=styleChain(pStyle)
            val pProps=listOfNotNull(pp)+chain.mapNotNull{it.first(W,"pPr")}+listOfNotNull(defaults?.desc(W,"pPr")?.firstOrNull())
            fun pVal(n:String,attr:String="val")=pProps.firstNotNullOfOrNull{it.first(W,n)?.w(attr)?.takeIf{v->v.isNotBlank()}}
            val runs=p.desc(W,"r").map{r->
                val prop=r.first(W,"rPr")
                val text=buildString { for(i in 0 until r.childNodes.length){val c=r.childNodes.item(i) as? Element ?: continue;if(c.namespaceURI==W) when(c.localName){"t"->append(c.textContent);"tab"->append('\t');"br"->if(c.w("type")!="page")append('\n')}} }
                val props=listOfNotNull(prop)+styleChain(prop?.first(W,"rStyle")?.w("val").orEmpty()).mapNotNull{it.first(W,"rPr")}+chain.mapNotNull{it.first(W,"rPr")}+listOfNotNull(defaults?.desc(W,"rPr")?.firstOrNull())
                fun valOf(n:String,attr:String="val")=props.firstNotNullOfOrNull{it.first(W,n)?.w(attr)?.takeIf{v->v.isNotBlank()}}
                fun flag(n:String)=props.firstNotNullOfOrNull{it.first(W,n)}?.w("val")?.let{it !in listOf("0","false","off")}==true
                WordRun(text,flag("b"),flag("i"),valOf("sz")?.toIntOrNull()?.coerceIn(12,144),valOf("color"),valOf("rFonts","ascii"))
            }
            val drawings=p.desc(W,"drawing")
            val pics=drawings.flatMap{d->d.desc(A,"blip").mapNotNull{b->rel[b.getAttributeNS(R,"embed")]?.takeIf{it.startsWith("word/media/")&&it in parts}?.let{target->target to d.desc("http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing","extent").firstOrNull()?.getAttribute("cx")?.toLongOrNull()}}}
            WordParagraph(runs,pVal("jc")?:"left",pics.map{it.first},pProps.firstNotNullOfOrNull{it.first(W,"pageBreakBefore")}?.w("val")?.let{it !in listOf("0","false","off")}==true,pics.map{it.second},pVal("spacing","before")?.toIntOrNull()?.coerceIn(0,2000)?:0,pVal("spacing","after")?.toIntOrNull()?.coerceIn(0,2000)?:0)
        }
    }
    val path="word/document.xml"
    val root=xml(path) ?: error("DOCX sin documento principal")
    val body=root.first(W,"body") ?: error("DOCX sin cuerpo")
    val sect=body.desc(W,"sectPr").lastOrNull()
    val size=sect?.first(W,"pgSz");val mar=sect?.first(W,"pgMar")
    val rel=rels(path)
    fun section(name:String):List<WordParagraph>{
        val refs=sect?.children(W,name).orEmpty()
        val e=refs.firstOrNull{it.w("type")=="default"} ?: refs.firstOrNull() ?: return emptyList()
        val target=rel[e.getAttributeNS(R,"id")] ?: return emptyList()
        return paragraphs(xml(target),target)
    }
    fun dimension(n:String,d:Int)=size?.w(n)?.toIntOrNull()?.coerceIn(3000,40000)?:d
    fun margin(n:String)=mar?.w(n)?.toIntOrNull()?.coerceIn(0,10000)?:1440
    return WordStructure(paragraphs(body,path),section("headerReference"),section("footerReference"),parts.filterKeys{it.startsWith("word/media/")},dimension("w",11906),dimension("h",16838),listOf(margin("left"),margin("top"),margin("right"),margin("bottom")))
}
