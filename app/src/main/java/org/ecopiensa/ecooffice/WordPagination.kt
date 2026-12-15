package org.ecopiensa.ecooffice

import kotlin.math.ceil

internal data class WordPage(val firstParagraph:Int,val paragraphs:List<WordParagraph>)

// Estimated flow layout in twips; explicit page breaks are honored.
// A paragraph taller than the available page remains visible, not clipped.
internal fun paginateWord(doc:WordStructure):List<WordPage>{
    val width=(doc.width-doc.margins[0]-doc.margins[2]).coerceAtLeast(1000)
    fun estimate(p:WordParagraph):Int{
        val font=(p.runs.maxOfOrNull{it.halfPoints?:22}?:22)*10
        val chars=(width/(font*.52)).toInt().coerceAtLeast(1)
        val lines=p.runs.joinToString(""){it.text}.split('\n').sumOf{ceil(it.length.toDouble()/chars).toInt().coerceAtLeast(1)}
        val images=p.pictureWidths.mapIndexed{i,cx->
            val w=(cx?.div(635L)?:width.toLong()).coerceIn(1,width.toLong())
            val b=doc.media[p.pictures.getOrNull(i)]
            // Conservative fallback for image heights; actual dimensions render in the view.
            if(b!=null) (w*.75).toInt() else 0
        }.sum()
        return lines*(font*1.2).toInt()+p.before+p.after+images
    }
    val room=(doc.height-doc.margins[1]-doc.margins[3]-doc.header.sumOf(::estimate)-doc.footer.sumOf(::estimate)).coerceAtLeast(1000)
    val result=mutableListOf<WordPage>();var start=0;var used=0;val current=mutableListOf<WordParagraph>()
    for((index,p) in doc.body.withIndex()){
        val h=estimate(p)
        if(current.isNotEmpty()&&(p.breakBefore||used+h>room)){
            result.add(WordPage(start,current.toList()));current.clear();used=0;start=index
        }
        current.add(p);used+=h
    }
    if(current.isNotEmpty()||result.isEmpty())result.add(WordPage(start,current.toList()))
    return result
}
