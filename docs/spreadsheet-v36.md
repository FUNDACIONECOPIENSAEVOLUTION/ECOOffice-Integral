# V36: hojas XLSX y ODS sin conexión

## Implementación
- Motor JVM/Android sin bibliotecas nuevas: lee paquetes ZIP/XML de XLSX y ODS de forma local. XLSX respeta el orden de hojas y sus relaciones internas, incluye cadenas compartidas y enriquecidas, texto en línea, números, booleanos y posiciones de celda dispersas. ODS interpreta tablas, grupos, repeticiones y valores textuales o numéricos.
- Selección de hojas, navegación paginada (20 filas visibles), desplazamiento horizontal y zoom heredado de DocumentPreview. Las fórmulas se identifican; se muestra su valor almacenado si existe, nunca se ejecutan ni se recalculan.
- Solo lectura; no modifica archivos originales. Los filtros Android VIEW/SEND incorporan XLSX, ODS, ODT, PPTX y ODP. No se amplían permisos ni se altera applicationId o configuración de firma.
- Límites: 16 hojas, 200 filas, 40 columnas, 2.000 caracteres por celda, un millón de caracteres por libro; archivo descomprimido hasta 64 MiB, partes XML hasta 8 MiB, 24 MiB retenidos. Se rechazan DTD, entidades externas, nombres ZIP repetidos, coordenadas incorrectas y rutas de hojas no compatibles. No hay extracción al disco ni resolución de enlaces remotos.
- La interfaz indica los límites y que los valores no tienen formato. No están implementados estilos, fechas formateadas, gráficos, imágenes, celdas combinadas, recálculo ni edición/guardado XLSX/ODS. No se presenta como un motor completo Excel/Calc. Los libros con variantes OOXML estrictas y rutas no convencionales pueden rechazarse.

## Evidencia
Cuatro pruebas JVM con paquetes ZIP/XML reales generados en memoria: relaciones/orden y valores XLSX; ODS con repeticiones y espacios; límites; rechazo de archivos malformados y XML inseguro. Las cuatro se ejecutaron mediante Java 21 con objetivo de compilación Java 17. JUnit integra las mismas pruebas en `testDebugUnitTest`. El resultado del nuevo workflow Android debe consultarse en Actions; la prueba local no implica compilación de Compose ni firma de APK.

Prueba adicional de interoperabilidad local: se generaron libros XLSX independientes con openpyxl y XlsxWriter; XlsxWriter se convirtió a ODS con LibreOffice Calc en modo headless. El lector JVM abrió los tres archivos, conservó el orden de dos hojas y los valores dispersos (texto, 42, Tuluá) y reconoció la fórmula C3*2, con 84 almacenado en XlsxWriter y LibreOffice. No valida representación visual Android.

## Aceptación pendiente
En Motorola Android 12: abrir desde SAF y desde aplicaciones externas, alternar hojas, cambiar páginas, probar zoom y desplazamientos con celdas extensas, modo avión, reabrir y verificar que no cambia el archivo original. Probar archivos creados por LibreOffice y Excel con datos mixtos, varias hojas y fórmulas. Verificar que el APK publicado mantiene el certificado de V35 y que se instala como actualización. No considerar la suite estable por estas pruebas únicamente.
