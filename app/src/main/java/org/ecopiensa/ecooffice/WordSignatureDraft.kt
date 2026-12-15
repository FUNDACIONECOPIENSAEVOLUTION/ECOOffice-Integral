package org.ecopiensa.ecooffice
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import java.io.File
import java.security.MessageDigest
import java.io.DataInputStream
import java.io.DataOutputStream

internal object WordSignatureDraft {
 data class Draft(val bitmap:Bitmap,val page:Int,val x:Float,val y:Float,val width:Float,val behind:Boolean)
 private fun file(context:Context,uri:Uri):AtomicFile {
    val key=MessageDigest.getInstance("SHA-256").digest(uri.toString().toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 255)}
    val dir=File(context.noBackupFilesDir,"word-signature-drafts").apply{mkdirs()}
    return AtomicFile(File(dir,key+".draft"))
 }
 fun save(context:Context,uri:Uri,draft:Draft){
    val target=file(context,uri);val stream=target.startWrite()
    try{
       val out=DataOutputStream(stream)
       out.writeInt(1);out.writeInt(draft.page);out.writeFloat(draft.x);out.writeFloat(draft.y);out.writeFloat(draft.width);out.writeBoolean(draft.behind)
       check(draft.bitmap.compress(Bitmap.CompressFormat.PNG,100,out))
       out.flush();target.finishWrite(stream)
    }catch(e:Exception){target.failWrite(stream);throw e}
 }
 fun load(context:Context,uri:Uri):Draft?{
    val target=file(context,uri)
    if(!target.baseFile.isFile)return null
    return target.openRead().use{stream->
        val input=DataInputStream(stream)
        require(input.readInt()==1)
        val page=input.readInt();val x=input.readFloat();val y=input.readFloat();val width=input.readFloat();val behind=input.readBoolean()
        require(page>=0&&x in 0f..1f&&y in 0f..1f&&width in .05f..0.9f)
        val bitmap=BitmapFactory.decodeStream(input)?:error("Borrador inválido")
        Draft(bitmap,page,x,y,width,behind)
    }
 }
 fun clear(context:Context,uri:Uri){file(context,uri).delete()}
}
