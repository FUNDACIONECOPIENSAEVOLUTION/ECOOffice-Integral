# V15 — inserción de firma o imagen en PDF

Exportar firma PNG con EcoInk, abrir PDF, elegir Insertar firma / imagen, seleccionar PNG, ajustar posición y ancho, guardar copia. Rust calcula la geometría con límites y conserva proporción. PDFBox escribe la imagen sobre el contenido existente. No modifica original. Solo páginas sin rotación; no es firma criptográfica. Pendientes vista previa interactiva, firma DOCX, OCR, edición fiel, conversiones. Pruebas Rust: esquinas, proporción y entrada inválida. CI y prueba física pendientes.
