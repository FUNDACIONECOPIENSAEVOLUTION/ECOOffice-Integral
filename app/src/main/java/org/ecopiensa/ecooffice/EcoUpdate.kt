package org.ecopiensa.ecooffice
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal object EcoUpdate {
    private const val repo = "FUNDACIONECOPIENSAEVOLUTION/ECOOffice-Integral"
    data class Release(val tag:String,val url:String,val digest:String,val versionCode:Long)
    private fun connect(url:String): HttpsURLConnection {
        val u=URL(url)
        require(u.protocol=="https" && u.host in setOf("api.github.com","github.com","release-assets.githubusercontent.com","objects.githubusercontent.com"))
        return (u.openConnection() as HttpsURLConnection).apply {
            connectTimeout=15000; readTimeout=30000; instanceFollowRedirects=false
            setRequestProperty("User-Agent","ECOOffice-Update")
        }
    }
    private fun <T> read(url:String, block:(java.io.InputStream)->T):T {
        var next=url
        repeat(6) {
            val c=connect(next)
            try {
                val code=c.responseCode
                if(code in listOf(301,302,303,307,308)) {
                    next=URL(URL(next),c.getHeaderField("Location") ?: error("Redirección inválida")).toString()
                } else {
                    require(code==200) { if (code == 404 && next.endsWith("/releases/latest")) "Todavía no hay una actualización oficial publicada. Las compilaciones de prueba no aparecen aquí." else "GitHub HTTP "+code }
                    return c.inputStream.use(block)
                }
            } finally { c.disconnect() }
        }
        error("Demasiadas redirecciones")
    }
    fun latest():Release {
        val releases=read("https://api.github.com/repos/"+repo+"/releases?per_page=30") { input ->
            org.json.JSONArray(String(input.readNBytesCompat(2*1024*1024),Charsets.UTF_8))
        }
        val json=(0 until releases.length()).map { releases.getJSONObject(it) }
            .filter { !it.optBoolean("draft") && Regex("^android-v[0-9]+$").matches(it.optString("tag_name")) }
            .maxByOrNull { it.optString("tag_name").substringAfter("android-v").toLongOrNull() ?: -1L }
            ?: error("Todavía no hay una actualización publicada")
        val assets=json.getJSONArray("assets")
        for(i in 0 until assets.length()) {
            val asset=assets.getJSONObject(i)
            if(asset.optString("name")=="ECOOffice-Android.apk") {
                val digest=asset.optString("digest")
                require(digest.matches(Regex("sha256:[0-9a-fA-F]{64}"))) { "La publicación no incluye SHA-256" }
                val url=asset.getString("browser_download_url")
                require(url.startsWith("https://github.com/"+repo+"/releases/download/"))
                val tag=json.getString("tag_name")
                val code=Regex("^android-v([0-9]+)$").matchEntire(tag)?.groupValues?.get(1)?.toLongOrNull() ?: error("Etiqueta de versión incompatible")
                require(url=="https://github.com/"+repo+"/releases/download/"+tag+"/ECOOffice-Android.apk") {"URL de publicación incorrecta"}
                return Release(tag,url,digest.substringAfter(":"),code)
            }
        }
        error("No hay APK oficial en la publicación estable")
    }
    private fun java.io.InputStream.readNBytesCompat(max:Int):ByteArray {
        val out=java.io.ByteArrayOutputStream()
        val buf=ByteArray(8192)
        while(true) { val n=read(buf); if(n<0) break; require(out.size()+n<=max); out.write(buf,0,n) }
        return out.toByteArray()
    }

    @Suppress("DEPRECATION")
    fun installedVersion(context:Context):Long {
        val info=context.packageManager.getPackageInfo(context.packageName,0)
        return if(Build.VERSION.SDK_INT>=28) info.longVersionCode else info.versionCode.toLong()
    }
    fun installedLabel(context:Context):String {
        val info=context.packageManager.getPackageInfo(context.packageName,0)
        return (info.versionName ?: "?")+" (V"+installedVersion(context)+")"
    }
    fun openRelease(context:Context, release:Release) {
        require(release.versionCode>installedVersion(context)) {"Ya tienes esta versión o una superior"}
        require(release.tag=="android-v"+release.versionCode)
        context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/"+repo+"/releases/tag/"+release.tag)))
    }
    fun dismissed(context:Context, version:Long):Boolean =
        context.getSharedPreferences("eco_update_notices",Context.MODE_PRIVATE).getLong("seen",0L)>=version
    fun dismiss(context:Context, version:Long) {
        val p=context.getSharedPreferences("eco_update_notices",Context.MODE_PRIVATE)
        p.edit().putLong("seen",maxOf(version,p.getLong("seen",0L))).apply()
    }
}
@Composable
internal fun EcoUpdatePanel() {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var release by remember { mutableStateOf<EcoUpdate.Release?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Consulta las versiones oficiales en GitHub.") }
    Text("ECOUpdate · Actualizaciones")
    Text("Versión instalada: "+EcoUpdate.installedLabel(context))
    Text("ECOOffice no instala aplicaciones. El navegador y Android gestionan la descarga e instalación.")
    OutlinedButton(enabled=!busy,onClick={
        busy=true; release=null
        scope.launch {
            try {
                val r=withContext(Dispatchers.IO){EcoUpdate.latest()}
                if(r.versionCode>EcoUpdate.installedVersion(context)){release=r;status="Disponible: "+r.tag}
                else status="Ya tienes la versión publicada o una superior."
            } catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){status="Consulta no disponible: "+(e.message ?: "Sin conexión")}
            finally{busy=false}
        }
    }){Text("Buscar actualización")}
    release?.let { r ->
        Button(onClick={
            try {EcoUpdate.openRelease(context,r)}
            catch(e:Exception){status=e.message ?: "No se pudo abrir GitHub"}
        }){Text("Abrir descarga oficial en GitHub")}
        Text("Instala únicamente si Android acepta el APK. Si Play Protect lo rechaza, no continúes.")
        Text("SHA-256: "+r.digest)
    }
    if(busy) LinearProgressIndicator()
    Text(status)
}
@Composable
internal fun EcoUpdateOnOpen(document: Uri?) {
    val context=LocalContext.current
    var candidate by remember { mutableStateOf<EcoUpdate.Release?>(null) }
    LaunchedEffect(document) {
        try {
            val r=withContext(Dispatchers.IO){EcoUpdate.latest()}
            if(r.versionCode>EcoUpdate.installedVersion(context)&&!EcoUpdate.dismissed(context,r.versionCode)) candidate=r
        } catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){ /* Offline document access is unaffected. */ }
    }
    candidate?.let { r ->
        AlertDialog(onDismissRequest={EcoUpdate.dismiss(context,r.versionCode);candidate=null},
            title={Text("Actualización ECOOffice "+r.tag)},
            text={Text("Hay una versión de desarrollo disponible en GitHub. Puedes consultar la publicación o continuar trabajando. Android conserva sus controles de seguridad.")},
            confirmButton={TextButton(onClick={
                try {EcoUpdate.openRelease(context,r);EcoUpdate.dismiss(context,r.versionCode);candidate=null}
                catch(_:Exception){candidate=null}
            }){Text("Ver descarga oficial")}},
            dismissButton={TextButton(onClick={EcoUpdate.dismiss(context,r.versionCode);candidate=null}){Text("Ahora no")}})
    }
}
