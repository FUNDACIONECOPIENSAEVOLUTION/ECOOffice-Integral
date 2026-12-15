package org.ecopiensa.ecooffice

object NativeCore {
    private var loaded = false
    init { loaded = runCatching { System.loadLibrary("ecooffice_core") }.isSuccess }
    external fun classify(filename: String): String
    external fun inkBounds(points: FloatArray): FloatArray?
    fun inkBoundsSafe(points: FloatArray): FloatArray? = if (loaded) runCatching { inkBounds(points) }.getOrNull() else null
    fun classifySafe(filename: String): String = if (loaded) runCatching { classify(filename) }.getOrDefault("Archivo") else "Archivo"
}
