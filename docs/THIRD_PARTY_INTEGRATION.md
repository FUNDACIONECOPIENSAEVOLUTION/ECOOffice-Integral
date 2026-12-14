# ECOOffice — Integraciones y atribución

## Componentes incorporados
- AndroidX / Jetpack Compose: https://github.com/androidx/androidx
- PDFBox Android: https://github.com/TomRoush/PdfBox-Android
- Apache PDFBox: https://pdfbox.apache.org/
- Rust: https://www.rust-lang.org/

Este inventario inicial no sustituye los avisos legales de cada dependencia directa o transitiva. Antes de distribuir, generar inventario SBOM, comprobar licencias de las versiones efectivas y empaquetar sus textos y avisos correspondientes.

## Candidatos (no integrados todavía)
LibreOffice / LibreOfficeKit, Collabora Online, Tesseract, OpenCV, PaddleOCR, llama.cpp, Vosk y Whisper. Verificar licencia por componente, versión, modelos, fuentes y recursos; documentar origen, modificaciones y obligaciones de redistribución. No presentar sus funciones como propias ni afirmar integración hasta verificarla.

## Publicación
- Cada APK debe corresponder a un commit identificable y versionCode creciente.
- Publicar únicamente artefactos probados, con SHA-256 y firma compatible.
- Nunca publicar claves privadas ni credenciales.
- Mantener avisos originales y ofrecer código fuente correspondiente cuando sea obligatorio.
- La firma debug existente es exclusivamente para pruebas; planificar migración explícita a producción.
- El actualizador requiere autorización de Android y no debe eludirla.
