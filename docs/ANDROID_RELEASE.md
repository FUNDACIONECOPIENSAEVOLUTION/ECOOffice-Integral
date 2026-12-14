# Publicación compatible con ECOUpdate

ECOUpdate consulta /releases/latest y exige un APK llamado ECOOffice-Android.apk, SHA-256, etiqueta android-vN, versionCode creciente y el mismo certificado que la aplicación instalada. Actions produce artefactos de prueba, no una actualización.

## Identificar la firma instalada
Desde un PC autorizado con Android SDK y ADB, ejecutar:
```sh
adb shell pm path org.ecopiensa.ecooffice
adb pull RUTA_BASE_APK ecooffice-installed.apk
apksigner verify --print-certs ecooffice-installed.apk
```
Sustituir RUTA_BASE_APK por la ruta base.apk devuelta sin prefijo package:. También se puede inspeccionar el APK original que se instaló. Registrar únicamente la huella pública SHA-256.

## Configurar la firma
Conservar el keystore original fuera del repositorio. Si la instalación fue firmada con un keystore temporal de CI que ya no existe, su clave privada no puede recuperarse del APK. No inventar una clave ni desinstalar sin plan de respaldo/migración.
En Settings > Secrets and variables > Actions configurar los secretos ECOOFFICE_KEYSTORE_B64, ECOOFFICE_STORE_PASSWORD, ECOOFFICE_KEY_PASSWORD, ECOOFFICE_KEY_ALIAS y la variable ECOOFFICE_INSTALLED_CERT_SHA256. No pegar claves en chats ni commits.
Una vez verificadas las pruebas físicas, licencias, SBOM y autorización de distribución, ejecutar Android APK (Rust + Kotlin) desde main con publish_signed y release_checks_confirmed activados. El flujo compila release, firma, compara certificado, comprueba paquete y versión, genera SHA-256 y publica en Releases. No sobrescribe versiones previas.
La publicación no se habilita en cada push hasta verificar la firma y las condiciones de distribución. El APK de debug sigue disponible para pruebas, pero puede ser incompatible con la firma instalada.
