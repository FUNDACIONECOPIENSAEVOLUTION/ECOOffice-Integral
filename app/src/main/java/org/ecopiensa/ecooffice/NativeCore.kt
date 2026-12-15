package org.ecopiensa.ecooffice

object NativeCore {
    private var loaded = false
    init { loaded = runCatching { System.loadLibrary("ecooffice_core") }.isSuccess }
    external fun classify(filename: String): String
    external fun scanPixels(pixels:IntArray,width:Int,height:Int,binary:Boolean):IntArray?
    external fun imagePlacement(pw:Float,ph:Float,aspect:Float,x:Float,y:Float,width:Float):FloatArray?
    external fun paginateText(text: String): Array<String>?
    fun paginateSafe(text: String): List<String> = if (loaded) runCatching { paginateText(text)?.toList() ?: listOf(text) }.getOrDefault(listOf(text)) else listOf(text)
    external fun inkBounds(points: FloatArray): FloatArray?
    fun inkBoundsSafe(points: FloatArray): FloatArray? = if (loaded) runCatching { inkBounds(points) }.getOrNull() else null
    fun classifySafe(filename: String): String = if (loaded) runCatching { classify(filename) }.getOrDefault("Archivo") else "Archivo"
}
