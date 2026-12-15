package org.ecopiensa.ecooffice
import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

internal object EcoOcr {
    @Synchronized fun recognize(context:Context,bitmap:Bitmap,language:String):String {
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
            return api.getUTF8Text().orEmpty().take(500000)
        }finally{api.recycle()}
    }
}
