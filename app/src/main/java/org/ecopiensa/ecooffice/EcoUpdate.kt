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
import android.content.ContentValues
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.os.Environment
import android.app.DownloadManager
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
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
    @Suppress("DEPRECATION")
    suspend fun downloadVerified(context:Context,release:Release,onProgress:(Float)->Unit):Uri {
        require(Build.VERSION.SDK_INT>=29) {"En Android 8 y 9 utiliza la descarga oficial del navegador."}
        require(release.versionCode>installedVersion(context)) {"Ya tienes esta versión o una superior"}
        require(release.url=="https://github.com/"+repo+"/releases/download/"+release.tag+"/ECOOffice-Android.apk")
        val job=coroutineContext
        val temp=File.createTempFile("eco-update-", ".apk",context.cacheDir)
        var published:Uri?=null
        try {
            val hash=MessageDigest.getInstance("SHA-256")
            var total=0L
            read(release.url){input->
                temp.outputStream().use{out->
                    val buffer=ByteArray(65536)
                    while(true){
                        job.ensureActive()
                        val n=input.read(buffer);if(n<0)break
                        total+=n;require(total<=250L*1024*1024){"APK demasiado grande"}
                        hash.update(buffer,0,n);out.write(buffer,0,n)
                        onProgress(-total.toFloat()/1048576f)
                    }
                }
            }
            require(hash.digest().joinToString(""){"%02x".format(it.toInt() and 255)}.equals(release.digest,true)){"SHA-256 incorrecto"}
            val pm=context.packageManager
            val flags=if(Build.VERSION.SDK_INT>=28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
            val current=pm.getPackageInfo(context.packageName,flags)
            val candidate=pm.getPackageArchiveInfo(temp.absolutePath,flags)?:error("APK inválido")
            require(candidate.packageName==context.packageName && candidate.longVersionCode==release.versionCode){"Paquete o versión incorrectos"}
            val old=current.signingInfo?.apkContentsSigners
            val fresh=candidate.signingInfo?.apkContentsSigners
            require(!old.isNullOrEmpty()&&!fresh.isNullOrEmpty()&&old.toSet()==fresh.toSet()){"Firma distinta"}
            job.ensureActive()
            val resolver=context.contentResolver
            val values=ContentValues().apply{
                put(MediaStore.MediaColumns.DISPLAY_NAME,"ECOOffice-V"+release.versionCode+".apk")
                put(MediaStore.MediaColumns.MIME_TYPE,"application/vnd.android.package-archive")
                put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING,1)
            }
            val target=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values)?:error("No se pudo guardar en Descargas")
            published=target
            (resolver.openOutputStream(target,"w")?:error("Destino inaccesible")).use{out->temp.inputStream().use{it.copyTo(out)}}
            job.ensureActive()
            check(resolver.update(target,ContentValues().apply{put(MediaStore.MediaColumns.IS_PENDING,0)},null,null)==1)
            published=null
            return target
        } finally {
            temp.delete()
            published?.let{runCatching{context.contentResolver.delete(it,null,null)}}
        }
    }
    fun openDownloads(context:Context) {
        context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
    }
    fun directBrowser(context:Context,release:Release) {
        require(release.versionCode>installedVersion(context))
        context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(release.url)))
    }
    fun dismissed(context:Context, version:Long):Boolean =
        context.getSharedPreferences("eco_update_notices",Context.MODE_PRIVATE).getLong("seen",0L)>=version
    fun dismiss(context:Context, version:Long) {
        val p=context.getSharedPreferences("eco_update_notices",Context.MODE_PRIVATE)
        p.edit().putLong("seen",maxOf(version,p.getLong("seen",0L))).apply()
    }
}
@Composable
private fun UpdateDownload(release:EcoUpdate.Release,onDone:()->Unit={}){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember(release){mutableStateOf(false)}
    var ready by remember(release){mutableStateOf(false)}
    var status by remember(release){mutableStateOf("")}
    Button(enabled=!busy,onClick={
        if(ready){try{EcoUpdate.openDownloads(context)}catch(_:Exception){status="Abre Archivos > Descargas."}}
        else if(Build.VERSION.SDK_INT<29){try{EcoUpdate.directBrowser(context,release);onDone()}catch(e:Exception){status=e.message.orEmpty()}}
        else{
            busy=true;status="Descargando…"
            scope.launch{
                try{
                    withContext(Dispatchers.IO){
                        EcoUpdate.downloadVerified(context,release){mb->status="Descargando: "+String.format(java.util.Locale.ROOT,"%.1f",-mb)+" MB"}
                    }
                    ready=true;status="APK verificado y guardado en Descargas. Ábrelo y confirma la actualización en Android."
                    onDone()
                }catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){status=e.message?:"No se pudo descargar"}
                finally{busy=false}
            }
        }
    }){Text(if(ready)"Abrir Descargas" else "Actualizar ECOOffice")}
    if(busy) LinearProgressIndicator()
    if(status.isNotBlank()) Text(status)
}
@Composable
internal fun EcoUpdatePanel() {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var release by remember { mutableStateOf<EcoUpdate.Release?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Consulta las versiones oficiales.") }
    Text("ECOUpdate · Actualizaciones")
    Text("Versión instalada: "+EcoUpdate.installedLabel(context))
    OutlinedButton(enabled=!busy,onClick={
        busy=true;release=null
        scope.launch{
            try{
                val r=withContext(Dispatchers.IO){EcoUpdate.latest()}
                if(r.versionCode>EcoUpdate.installedVersion(context)){release=r;status="Disponible: "+r.tag}
                else status="Ya tienes la versión publicada o una superior."
            }catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:Exception){status="Consulta no disponible: "+(e.message?:"Sin conexión")}
            finally{busy=false}
        }
    }){Text("Buscar actualización")}
    release?.let{UpdateDownload(it)}
    if(busy) LinearProgressIndicator()
    Text(status)
}
@Composable
internal fun EcoUpdateOnOpen(document:Uri?){
    val context=LocalContext.current
    var candidate by remember{mutableStateOf<EcoUpdate.Release?>(null)}
    LaunchedEffect(document){
        try{
            val r=withContext(Dispatchers.IO){EcoUpdate.latest()}
            if(r.versionCode>EcoUpdate.installedVersion(context)&&!EcoUpdate.dismissed(context,r.versionCode))candidate=r
        }catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:Exception){}
    }
    candidate?.let{r->
        AlertDialog(onDismissRequest={EcoUpdate.dismiss(context,r.versionCode);candidate=null},
            title={Text("Actualización ECOOffice "+r.tag)},
            text={Text("Descarga directa desde GitHub. Android conserva la confirmación y los controles de instalación.")},
            confirmButton={UpdateDownload(r){EcoUpdate.dismiss(context,r.versionCode)}},
            dismissButton={TextButton(onClick={EcoUpdate.dismiss(context,r.versionCode);candidate=null}){Text("Cerrar")}})
    }
}
