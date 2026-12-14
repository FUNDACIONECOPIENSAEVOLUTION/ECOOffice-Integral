# ECOOffice Integral

Suite documental unificada de Fundación Ecopiensa Evolution. **MVP Android**, con interfaz Kotlin/Jetpack Compose y núcleo **Rust** compilado como biblioteca nativa ARM64/ARMv7/x86_64.

## Estado real
- ✅ Selección de archivos por Storage Access Framework (SAF), sin acceso indiscriminado al almacenamiento.
- ✅ Interfaz oscura moderna, acceso al archivo, compartir y menú contextual radial.
- ✅ Núcleo Rust para identificación de formatos por extensión y propiedades de archivo; JNI.
- ✅ Visualización de PDF mediante PdfRenderer de Android (solo lectura), texto plano y CSV.
- ✅ Escanear/importar documentos mediante el selector del sistema (no OCR todavía).
- 🚧 Edición avanzada DOCX/XLSX/PPTX, OCR offline, PDF editable y conversiones fieles: **no implementadas aún**.
- 🚧 Escritorio Windows/Linux: planificado, no compilado.

## Compilación
[Android CI](../../actions/workflows/android.yml) genera un APK **debug firmado automáticamente por Android SDK para pruebas**, no una firma de distribución. Descargue el artefacto `ecooffice-debug-apk` desde la ejecución exitosa. Para su teléfono use `app-debug.apk`. Android puede solicitar autorización para instalar APK desde el navegador/gestor de archivos. No habilite permisos adicionales innecesarios.

No suba keystores, contraseñas ni claves privadas al repositorio público. Para publicación se requiere un keystore propio fuera del repo y un flujo de firma protegido.

## Marca
Logotipo oficial cargado por el propietario: `logo ecopiensa  traspaewncia.png`.
Imagen de identidad visual: `Ícono ECOOffice Integral con herramientas digitales.png`.
La aplicación utiliza el logotipo real de la Fundación desde los recursos del repositorio. No sustituirlo por símbolos genéricos.

## Arquitectura
`app/`: UI Kotlin + Android; `rust/`: biblioteca compartida; `.github/workflows/`: compilación automatizada.
Licencia del código propio: Apache-2.0 (a confirmar por el titular de los activos). Las marcas/recursos gráficos conservan sus derechos respectivos.
