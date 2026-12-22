# V41 — Edición de celdas ODS (alfa)
 
## Alcance real
- Vista de valores y edición local de hasta 256 celdas constantes existentes con texto sencillo o números en varias hojas. El fichero original no se sobrescribe.
- Se conserva el estilo de la celda y el resto de las partes ZIP; se modifica solo `content.xml`. El resultado empieza por el mimetype ODF sin compresión.
- La copia se prepara en caché privada, se comprueba la huella SHA-256 del original, se reabre el paquete preparado y se exporta por SAF. Se limpia la caché al terminar. No se transmite el contenido.
- Bloqueo de celdas/fila repetidas, combinadas, cubiertas, fórmulas, tipos no compatibles, validaciones, documentos cifrados, firmados o con scripts/macros, hojas protegidas o con fórmulas matriciales. Límite ZIP de 64 MiB y máximo 4096 entradas. Se preservan las fórmulas y sus valores almacenados; no se recalculan dentro de la app.

## Evidencia obtenida antes de publicar
- Java 21, compilación con nivel fuente/destino 17: `OdsEditorFixtures` (2 grupos) y `XlsxEditorFixtures` (3 grupos) ejecutados directamente; todos aprobados. Las clases JUnit invocan las mismas pruebas en Android CI.
- Prueba con ODS de dos hojas convertido anteriormente por LibreOffice: cambio de A1 a texto con espacios, tabulador, salto de línea y acentos, y C3 a 78.25. Reapertura con SpreadsheetPreview: ambos valores correctos, fórmulas D3/E3 intactas y segunda hoja sin cambios. Verificación independiente con Python zipfile y ElementTree: CRC correctos, mimetype primero y almacenado sin extras, partes distintas de content.xml idénticas y tipo/valor correctos. No se ejecutó LibreOffice para reabrir la copia en este entorno.
- Casos sintéticos: originales intactos; estilos; edición en otra hoja; rechazo de fórmulas, combinaciones, repetición, texto enriquecido, valores fuera de rango, macros, firmas, cifrado y matrices.

## Pendiente
Aceptación en Android/Motorola: selección de celda, desplazamiento, guardado y reapertura en LibreOffice/Excel; cancelación, recuperación de cambios tras cierre, TalkBack, funcionamiento sin red. No hay inserción de celdas, cálculo, estilos editables ni fidelidad visual total. El guardado en proveedores SAF que fallen puede dejar un destino incompleto: se informa al usuario y no se modifica el origen.
