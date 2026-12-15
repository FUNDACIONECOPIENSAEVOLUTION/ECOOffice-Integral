# EcoInk v12

Firma manuscrita separada del visor, colores, grosores, deshacer/rehacer y exportación PNG transparente mediante SAF. Rust valida coordenadas y calcula el recorte; Kotlin captura gestos y Android rasteriza. No se modifica el documento original. No es una firma criptográfica. Pendientes: insertar en DOCX/PDF, capas, mover/redimensionar en página, OCR y pruebas físicas. Pruebas Rust: puntos inválidos, límites, recorte y borde. Verificar CI y comprobar exportación con un dedo, undo/redo y transparencia en Motorola antes de publicar.
