package org.ecopiensa.ecooffice

import android.content.Context
import android.content.ClipData
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.security.MessageDigest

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
    fun usesPlayChannel(context:Context):Boolean {
        val permissions=context.packageManager.getPackageInfo(context.packageName,PackageManager.GET_PERMISSIONS).requestedPermissions
        return permissions?.contains("android.permission.REQUEST_INSTALL_PACKAGES") != true
    }
    fun openPlay(context:Context) {
        val id=context.packageName
        try {context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("market://details?id="+id)).setPackage("com.android.vending"))}
        catch(_:android.content.ActivityNotFoundException){context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://play.google.com/store/apps/details?id="+id)))}
    }
    fun installedLabel(context:Context):String {
        val info=context.packageManager.getPackageInfo(context.packageName,0)
        return (info.versionName ?: "?")+" (V"+installedVersion(context)+")"
    }
    @Suppress("DEPRECATION")
    fun installedVersion(context:Context):Long {
        val info=context.packageManager.getPackageInfo(context.packageName,0)
        return if(Build.VERSION.SDK_INT>=28) info.longVersionCode else info.versionCode.toLong()
    }
    @Suppress("DEPRECATION")
    fun verify(context:Context,file:File,expectedVersion:Long?=null) {
        val pm=context.packageManager
        val flags=if(Build.VERSION.SDK_INT>=28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val current=pm.getPackageInfo(context.packageName,flags)
        val candidate=pm.getPackageArchiveInfo(file.absolutePath,flags) ?: error("APK inválido")
        require(candidate.packageName==context.packageName) { "Paquete incorrecto" }
        val oldVersion=if(Build.VERSION.SDK_INT>=28) current.longVersionCode else current.versionCode.toLong()
        val newVersion=if(Build.VERSION.SDK_INT>=28) candidate.longVersionCode else candidate.versionCode.toLong()
        require(expectedVersion==null || newVersion==expectedVersion) {"La versión del APK no coincide con la publicación"}
        require(newVersion>oldVersion) { "La versión no es superior a la instalada" }
        val old=if(Build.VERSION.SDK_INT>=28) current.signingInfo?.apkContentsSigners else current.signatures
        val fresh=if(Build.VERSION.SDK_INT>=28) candidate.signingInfo?.apkContentsSigners else candidate.signatures
        require(!old.isNullOrEmpty() && !fresh.isNullOrEmpty() && old.toSet()==fresh.toSet()) { "Firma distinta: instalación bloqueada" }
    }
    fun installerIntent(context:Context,file:File):Intent {
        require(!usesPlayChannel(context)) {"Las actualizaciones de esta edición se gestionan mediante Google Play"}
        verify(context,file)
        require(context.packageManager.canRequestPackageInstalls()) {"Android requiere permiso de instalación para ECOOffice"}
        val uri=FileProvider.getUriForFile(context,context.packageName+".updates",file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri,"application/vnd.android.package-archive")
            clipData=ClipData.newRawUri("ECOOffice APK",uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_RETURN_RESULT,true)
        }
    }
    fun download(context:Context,release:Release):File {
        require(!usesPlayChannel(context)) {"Canal Google Play: descarga externa deshabilitada"}
        require(release.versionCode>installedVersion(context)) { "Ya tienes esta versión o una superior" }
        val dir=File(context.cacheDir,"updates").apply { mkdirs() }
        val file=File.createTempFile("ecooffice-",".apk",dir)
        try {
            val hash=MessageDigest.getInstance("SHA-256")
            read(release.url) { input ->
                file.outputStream().use { out ->
                    val buf=ByteArray(65536); var total=0L
                    while(true) { val n=input.read(buf); if(n<0) break; total+=n; require(total<=250L*1024*1024) { "APK demasiado grande" }; hash.update(buf,0,n); out.write(buf,0,n) }
                }
            }
            require(hash.digest().joinToString("") { "%02x".format(it.toInt() and 255) }.equals(release.digest,true)) { "SHA-256 incorrecto" }
            verify(context,file,release.versionCode)
            return file
        } catch(e:Exception) { file.delete(); throw e }
    }
}
@Composable
internal fun EcoUpdatePanel() {
    val context=LocalContext.current
    if(remember(context){EcoUpdate.usesPlayChannel(context)}) {
        Text("Versión instalada: "+EcoUpdate.installedLabel(context))
        Text("Canal Google Play · actualizaciones gestionadas por la tienda")
        OutlinedButton(onClick={EcoUpdate.openPlay(context)}){Text("Buscar actualización en Google Play")}
        return
    }
    val scope=rememberCoroutineScope()
    var release by remember { mutableStateOf<EcoUpdate.Release?>(null) }
    var apk by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Buscando actualizaciones…") }
    val installer=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){ result ->
        status=if(result.resultCode==android.app.Activity.RESULT_OK) "Android aceptó la instalación. Comprueba la versión al abrir ECOOffice." else "Android no confirmó la instalación. Revisa si fue cancelada o bloqueada por Play Protect. No desactives la protección."
    }
    val installed=remember { EcoUpdate.installedVersion(context) }
    Text("ECOUpdate · Actualizaciones")
    Text("Versión instalada: "+EcoUpdate.installedLabel(context))
    LaunchedEffect(Unit) {
        busy=true
        try {
            val latest=withContext(Dispatchers.IO) { EcoUpdate.latest() }
            if(latest.versionCode>installed) { release=latest; status="Actualización pendiente: "+latest.tag }
            else status="Ya cuentas con la última actualización publicada (V"+installed+")"
        } catch(e:kotlinx.coroutines.CancellationException) { throw e }
        catch(e:Exception) { status="Consulta automática no disponible: "+e.message }
        finally { busy=false }
    }
    OutlinedButton(enabled=!busy,onClick={
        busy=true; status="Buscando actualizaciones…"; release=null; apk?.delete(); apk=null
        scope.launch {
            try { val latest=withContext(Dispatchers.IO) { EcoUpdate.latest() }; if(latest.versionCode>installed) { release=latest; status="Actualización pendiente: "+latest.tag } else status="Ya cuentas con la última actualización publicada (V"+installed+")" }
            catch(e:kotlinx.coroutines.CancellationException) { throw e }
            catch(e:Exception) { status="No se pudo comprobar la última versión: "+(e.message ?: "Error de conexión") }
            finally { busy=false }
        }
    }) { Text("Buscar actualización") }
    release?.let { r ->
        OutlinedButton(enabled=!busy,onClick={
            busy=true; status="Descargando actualización…"
            scope.launch {
                try { apk?.delete(); apk=null; apk=withContext(Dispatchers.IO) { EcoUpdate.download(context,r) }; status="Actualización descargada y verificada. Lista para instalar." }
                catch(e:kotlinx.coroutines.CancellationException) { throw e }
                catch(e:Exception) { status=e.message ?: "Error de descarga" }
                finally { busy=false }
            }
        }) { Text("Descargar y verificar") }
    }
    apk?.let { file ->
        Button(onClick={
            try {
                if(!context.packageManager.canRequestPackageInstalls()) {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+context.packageName)))
                    status="Autoriza esta fuente y vuelve a pulsar Instalar"
                } else {
                    status="Instalación pendiente de confirmación de Android"
                    installer.launch(EcoUpdate.installerIntent(context,file))
                }
            } catch(e:Exception) { status=e.message ?: "No se pudo abrir instalador" }
        }) { Text("Instalar actualización") }
    }
    if(busy) LinearProgressIndicator()
    if(status.isNotBlank()) Text(status)
}

@Composable
internal fun EcoUpdateOnOpen(document: Uri?) {
    val context=LocalContext.current
    if(remember(context){EcoUpdate.usesPlayChannel(context)}) return
    val scope=rememberCoroutineScope()
    var candidate by remember { mutableStateOf<EcoUpdate.Release?>(null) }
    var ignored by remember { mutableStateOf<Long?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf<File?>(null) }
    val installer=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){ result ->
        status=if(result.resultCode==android.app.Activity.RESULT_OK) "Android aceptó la instalación. Comprueba la versión al abrir ECOOffice." else "Android no confirmó la instalación. Revisa si fue cancelada o bloqueada por Play Protect. No desactives la protección."
    }

    LaunchedEffect(document) {
        if(!busy && candidate==null) {
            try {
                val r=withContext(Dispatchers.IO){EcoUpdate.latest()}
                if(r.versionCode>EcoUpdate.installedVersion(context) && r.versionCode!=ignored) candidate=r
            } catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(_:Exception){ /* Offline access remains available. */ }
        }
    }
    candidate?.let { r ->
        AlertDialog(onDismissRequest={if(!busy){ignored=r.versionCode;candidate=null;ready?.delete();ready=null;status=""}},
            title={Text("Actualización ECOOffice "+r.tag)},
            text={Text(if(busy) "Descargando y verificando…" else status.ifBlank{"Nueva versión de desarrollo disponible. Puedes actualizar o continuar con tu documento."})},
            confirmButton={TextButton(enabled=!busy,onClick={
                fun install(file:File) {
                    try {
                        if(!context.packageManager.canRequestPackageInstalls()) {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+context.packageName)))
                            status="Autoriza la instalación y pulsa Instalar nuevamente."
                        } else {
                            status="Instalación pendiente de confirmación de Android"
                    installer.launch(EcoUpdate.installerIntent(context,file))
                        }
                    } catch(e:Exception){status=e.message ?: "Error de instalación"}
                }
                val file=ready
                if(file!=null) install(file) else {
                    busy=true
                    scope.launch {
                        try { val downloaded=withContext(Dispatchers.IO){EcoUpdate.download(context,r)}; ready=downloaded; status="Actualización descargada y verificada. Lista para instalar."; install(downloaded) }
                        catch(e:kotlinx.coroutines.CancellationException){throw e}
                        catch(e:Exception){status=e.message ?: "Error de descarga"}
                        finally {busy=false}
                    }
                }
            }){Text(if(ready==null)"Actualizar" else "Instalar")}},
            dismissButton={TextButton(enabled=!busy,onClick={ignored=r.versionCode;candidate=null;ready?.delete();ready=null;status=""}){Text("Ahora no")}})
    }
}
