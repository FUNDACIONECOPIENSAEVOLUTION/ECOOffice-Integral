# ECOOffice 0.8.0-alpha — navegación táctil

- PDF: pellizcar con dos dedos, desplazamiento vertical nativo y horizontal al ampliar; controles −, + y ajuste al ancho (100–300%).
- DOCX (texto), TXT/CSV/MD e imágenes compatibles con BitmapFactory: visor de pantalla completa, zoom táctil y desplazamiento. TXT/CSV/MD ya no se limita a 14 líneas; límite explícito de 500.000 caracteres. Carga de texto e imágenes fuera del hilo principal.
- DOCX no reproduce formato; XLSX, PPTX, ODT y OCR siguen pendientes. El PDF amplía el bitmap de vista previa, no renderiza aún en resolución dinámica.
- No se cambia applicationId ni se crea una nueva firma.

## Prueba de aceptación en Motorola
1. Actualizar sin desinstalar; comprobar versión 8 y conservación de datos.
2. Abrir PDF de varias páginas, desplazar con un dedo en ambos ejes, ampliar/reducir con dos y soltar un dedo sin salto.
3. Verificar límites 100–300%, ajuste al ancho, botones y selección de texto en DOCX/TXT.
4. Abrir imagen grande y CSV largo, volver al inicio con Atrás y compartir desde el menú.
5. Verificar extracción de texto y guardado de copia PDF.
6. Comprobar rotación, TalkBack, PDF grande y memoria del dispositivo.
7. Verificar que la compilación CI termina y que el APK de distribución usa la firma instalada; un artefacto debug de CI no es una actualización firmada equivalente.

Pendientes: pruebas físicas, zoom centrado en el punto de pellizco y render PDF por resolución, editores completos y OCR, publicación estable firmada.
