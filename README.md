# ECOOffice Integral

Suite documental unificada de Fundación Ecopiensa Evolution. **MVP Android**, con interfaz Kotlin/Jetpack Compose y núcleo **Rust** compilado como biblioteca nativa ARM64/ARMv7/x86_64.

## Estado real (V42 alfa, no estable)
- Selección SAF, apertura de documentos compatibles desde otras aplicaciones, compartir, zoom y tema de página.
- PDF: visor, firma manuscrita y herramientas; sin edición general del texto PDF.
- DOCX/ODT: vista estructurada y edición de párrafos compatibles DOCX, firmas y exportación; no motor WYSIWYG completo ni fidelidad de impresión garantizada.
- XLSX: vista local y edición acotada de celdas constantes existentes, guardado de copia conservando las demás partes; sin recálculo ni renderizado fiel. [V40 y pruebas](docs/xlsx-edit-v40.md). ODS: edición acotada de celdas constantes existentes, copia local y protección de estructuras complejas. [V41 y pruebas](docs/ods-edit-v41.md). CSV: edición acotada, guardado de copia y borradores recuperables (V38/V39). [V37](docs/csv-edit-v37.md) · [V36](docs/spreadsheet-v36.md).
- PPTX/ODP: vista textual por diapositiva en orden de presentación, con espacios y saltos explícitos; sin reproducción fiel del diseño ni edición. [V42 y pruebas](docs/slides-order-v42.md).
- Escáner multipágina, cámara, OCR ES/EN local y exportación a PDF buscable; aceptación física pendiente.
- Conversiones: imágenes a PDF, PDF a PNG en ZIP. Funcionamiento avanzado, cálculo de hojas, edición de presentaciones y más conversiones pendientes.
- Escritorio Windows/Linux: planificado, no compilado.

## Compilación y distribución
[CI Android](../../actions/workflows/android.yml) ejecuta pruebas Rust y JVM y genera artefactos de prueba. La publicación alfa firmada se condiciona a pruebas y verificación del certificado registrado. Consulte [publicaciones](../../releases) y los archivos SHA256SUMS, APK-SIGNATURE y permisos. Un APK debug no sustituye al APK firmado instalado; no desinstale para actualizar. La distribución estable exige aceptación física y las comprobaciones documentadas en [ANDROID_RELEASE.md](docs/ANDROID_RELEASE.md). No suba claves ni contraseñas.

## Marca
Logotipo oficial cargado por el propietario: `logo ecopiensa  traspaewncia.png`.
Imagen de identidad visual: `Ícono ECOOffice Integral con herramientas digitales.png`.
La aplicación utiliza el logotipo real de la Fundación desde los recursos del repositorio. No sustituirlo por símbolos genéricos.

## Arquitectura
`app/`: UI Kotlin + Android; `rust/`: biblioteca compartida; `.github/workflows/`: compilación automatizada.
Licencia del código propio: Apache-2.0 (a confirmar por el titular de los activos). Las marcas/recursos gráficos conservan sus derechos respectivos.
