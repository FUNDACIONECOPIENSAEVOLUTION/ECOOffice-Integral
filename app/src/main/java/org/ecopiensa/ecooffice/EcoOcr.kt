package org.ecopiensa.ecooffice
import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

internal object EcoOcr {
    data class Word(val text:String,val left:Int,val top:Int,val right:Int,val bottom:Int)
    @Synchronized fun recognize(context:Context,bitmap:Bitmap,language:String):String = withEngine(context,bitmap,language){it.getUTF8Text().orEmpty().take(500000)}
    @Synchronized fun words(context:Context,bitmap:Bitmap,language:String):List<Word> = withEngine(context,bitmap,language){api->
        api.getUTF8Text()
        val iterator=api.getResultIterator() ?: return@withEngine emptyList()
        val result=mutableListOf<Word>()
        val level=TessBaseAPI.PageIteratorLevel.RIL_WORD
        iterator.begin()
        do {
            val text=iterator.getUTF8Text(level)?.trim().orEmpty()
            val box=iterator.getBoundingRect(level)
            if(box!=null && text.isNotBlank() && box.width()>0 && box.height()>0)result.add(Word(text.take(256),box.left,box.top,box.right,box.bottom))
        }while(result.size<10000 && iterator.next(level))
        result
    }
    private fun <T> withEngine(context:Context,bitmap:Bitmap,language:String,block:(TessBaseAPI)->T):T {
        require(language in setOf("spa","eng","spa+eng"))
        require(bitmap.width.toLong()*bitmap.height<=4_000_000L)
        val root=File(context.filesDir,"ocr-4.1.0")
        val data=File(root,"tessdata").apply{mkdirs()}
        for(lang in language.split('+')){
            val target=File(data,"$lang.traineddata")
            if(!target.isFile||target.length()<100000){
                val tmp=File.createTempFile("model-", ".tmp",data)
                try{
                    context.assets.open("tessdata/$lang.traineddata").use{input->tmp.outputStream().use{input.copyTo(it)}}
                    require(tmp.length()>100000){"Modelo OCR incompleto"}
                    check(tmp.renameTo(target)){"No se pudo preparar el modelo OCR"}
                }finally{tmp.delete()}
            }
        }
        val api=TessBaseAPI()
        try{
            check(api.init(root.absolutePath,language,TessBaseAPI.OEM_LSTM_ONLY)){"No se pudo iniciar OCR"}
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            api.setImage(bitmap)
            return block(api)
        }finally{api.recycle()}
    }
}
