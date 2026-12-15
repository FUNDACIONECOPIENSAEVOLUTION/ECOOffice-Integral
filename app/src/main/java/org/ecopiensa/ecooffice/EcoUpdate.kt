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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.coroutineContext
import javax.net.ssl.HttpsURLConnection

internal object EcoUpdate {
    private const val repo = "FUNDACIONECOPIENSAEVOLUTION/ECOOffice-Integral"
    private val downloadLock=Mutex()
    private fun prefs(context:Context)=context.getSharedPreferences("eco_update_files",Context.MODE_PRIVATE)
    fun auto(context:Context)=prefs(context).getBoolean("auto",false)
    fun setAuto(context:Context,enabled:Boolean){prefs(context).edit().putBoolean("auto",enabled).apply()}
    private fun cleanupLocked(context:Context){
        // Only updater-owned cache files and explicitly recorded MediaStore rows.
        context.cacheDir.listFiles()?.filter{it.isFile&&it.name.matches(Regex("eco-update-.*\\.apk"))}?.forEach{it.delete()}
        val p=prefs(context)
        val installed=installedVersion(context)
        for((key,value) in p.all){
            if(value !is String)continue
            val pending=key.startsWith("pending:")
            val complete=key.startsWith("complete:")
            if(!pending&&!complete)continue
            val version=key.substringAfter(':').toLongOrNull()?:continue
            if(pending||version<=installed){
                val uri=Uri.parse(value)
                if(uri.scheme=="content"&&uri.authority=="media"){
                    val removed=runCatching{context.contentResolver.delete(uri,null,null)}.isSuccess
                    if(removed)p.edit().remove(key).apply()
                }
            }
        }
    }
    suspend fun cleanup(context:Context)=downloadLock.withLock{cleanupLocked(context)}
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
        val candidates=(0 until releases.length()).map { releases.getJSONObject(it) }
            .filter { !it.optBoolean("draft") && Regex("^android-v[0-9]+$").matches(it.optString("tag_name")) }
            .sortedByDescending { it.optString("tag_name").substringAfter("android-v").toLongOrNull() ?: -1L }
        for(json in candidates){
            val tag=json.optString("tag_name")
            val code=tag.substringAfter("android-v").toLongOrNull()?:continue
            val assets=json.optJSONArray("assets")?:continue
            for(i in 0 until assets.length()){
                val asset=assets.optJSONObject(i)?:continue
                if(asset.optString("name")!="ECOOffice-Android.apk" || asset.optString("state")!="uploaded")continue
                val digest=asset.optString("digest")
                val url=asset.optString("browser_download_url")
                if(!digest.matches(Regex("sha256:[0-9a-fA-F]{64}")))continue
                if(url!="https://github.com/"+repo+"/releases/download/"+tag+"/ECOOffice-Android.apk")continue
                return Release(tag,url,digest.substringAfter(":"),code)
            }
        }
        error("No hay una publicación Android completa con APK y SHA-256")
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
    suspend fun downloadVerified(context:Context,release:Release,onProgress:(Float)->Unit):Uri = downloadLock.withLock {
        cleanupLocked(context)
        require(Build.VERSION.SDK_INT>=29) {"En Android 8 y 9 utiliza la descarga oficial del navegador."}
        require(release.versionCode>installedVersion(context)) {"Ya tienes esta versión o una superior"}
        require(release.url=="https://github.com/"+repo+"/releases/download/"+release.tag+"/ECOOffice-Android.apk")
        val p=prefs(context)
        val completeKey="complete:"+release.versionCode
        val pendingKey="pending:"+release.versionCode
        p.getString(completeKey,null)?.let{saved->
            val uri=Uri.parse(saved)
            val valid=runCatching{
                require(uri.scheme=="content"&&uri.authority=="media")
                val digest=MessageDigest.getInstance("SHA-256")
                var total=0L
                (context.contentResolver.openInputStream(uri)?:error("Archivo no disponible")).use{input->
                    val buffer=ByteArray(65536)
                    while(true){val n=input.read(buffer);if(n<0)break;total+=n;require(total<=250L*1024*1024);digest.update(buffer,0,n)}
                }
                digest.digest().joinToString(""){"%02x".format(it.toInt() and 255)}.equals(release.digest,true)
            }.getOrDefault(false)
            if(valid)return@withLock uri
            runCatching{context.contentResolver.delete(uri,null,null)}
            p.edit().remove(completeKey).commit()
        }
        val job=coroutineContext
        val temp=File.createTempFile("eco-update-", ".apk",context.cacheDir)
        var published:Uri?=null
        try {
            val hash=MessageDigest.getInstance("SHA-256")
            var total=0L
            var lastReport=0L
            read(release.url){input->
                temp.outputStream().use{out->
                    val buffer=ByteArray(65536)
                    while(true){
                        job.ensureActive()
                        val n=input.read(buffer);if(n<0)break
                        total+=n;require(total<=250L*1024*1024){"APK demasiado grande"}
                        hash.update(buffer,0,n);out.write(buffer,0,n)
                        if(total-lastReport>=512*1024){lastReport=total;onProgress(-total.toFloat()/1048576f)}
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
            check(p.edit().putString(pendingKey,target.toString()).commit()){"No se pudo registrar descarga"}
            (resolver.openOutputStream(target,"w")?:error("Destino inaccesible")).use{out->temp.inputStream().use{it.copyTo(out)}}
            job.ensureActive()
            check(resolver.update(target,ContentValues().apply{put(MediaStore.MediaColumns.IS_PENDING,0)},null,null)==1)
            check(p.edit().remove(pendingKey).putString(completeKey,target.toString()).commit()){"No se pudo registrar APK verificado"}
            published=null
            return@withLock target
        } finally {
            temp.delete()
            published?.let{if(runCatching{context.contentResolver.delete(it,null,null)}.isSuccess)p.edit().remove(pendingKey).apply()}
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
    fun startDownload(){
        if(ready){try{EcoUpdate.openDownloads(context)}catch(_:Exception){status="Abre Archivos > Descargas."}}
        else if(Build.VERSION.SDK_INT<29){try{EcoUpdate.directBrowser(context,release);onDone()}catch(e:Exception){status=e.message.orEmpty()}}
        else{
            busy=true;status="Descargando…"
            scope.launch{
                try{
                    withContext(Dispatchers.IO){
                        EcoUpdate.downloadVerified(context,release){mb->scope.launch(Dispatchers.Main.immediate){if(busy)status="Descargando: "+String.format(java.util.Locale.ROOT,"%.1f",-mb)+" MB"}}
                    }
                    ready=true;status="APK verificado y guardado en Descargas. Ábrelo y confirma la actualización en Android."
                    onDone()
                }catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){status=e.message?:"No se pudo descargar"}
                finally{busy=false}
            }
        }
    }
    LaunchedEffect(release){if(EcoUpdate.auto(context)&&Build.VERSION.SDK_INT>=29&&!ready&&!busy)startDownload()}
    Button(enabled=!busy,onClick={startDownload()}){Text(if(ready)"Abrir Descargas" else "Actualizar ECOOffice")}
    if(busy) LinearProgressIndicator()
    if(status.isNotBlank()) Text(status)
}
@Composable private fun RowAutoUpdate(enabled:Boolean,onChange:(Boolean)->Unit){
    androidx.compose.foundation.layout.Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
        Checkbox(checked=enabled,onCheckedChange=onChange)
        Text("Descargar actualizaciones automáticamente")
    }
}
@Composable
internal fun EcoUpdatePanel() {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var release by remember { mutableStateOf<EcoUpdate.Release?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Consulta las versiones oficiales.") }
    var automatic by remember{mutableStateOf(EcoUpdate.auto(context))}
    Text("ECOUpdate · Actualizaciones")
    RowAutoUpdate(automatic){automatic=it;EcoUpdate.setAuto(context,it)}
    LaunchedEffect(Unit){withContext(Dispatchers.IO){EcoUpdate.cleanup(context)}}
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
            val r=withContext(Dispatchers.IO){EcoUpdate.cleanup(context);EcoUpdate.latest()}
            if(r.versionCode>EcoUpdate.installedVersion(context)&&(EcoUpdate.auto(context)||!EcoUpdate.dismissed(context,r.versionCode)))candidate=r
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
