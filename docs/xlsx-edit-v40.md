# V40: edición acotada XLSX sin conexión

- Edición de hasta 256 celdas constantes existentes por copia, texto literal o número decimal (máximo 15 dígitos significativos). Mantiene referencia de celda y estilo, hojas y demás partes ZIP sin modificar sus datos. Las cadenas compartidas simples se sustituyen por texto en línea sin renumerar índices; se elimina su contador opcional obsoleto. Se solicita recálculo al abrir en una aplicación de hojas de cálculo; ECOOffice no ejecuta fórmulas.
- La copia se construye en almacenamiento privado, compara SHA-256 del original con el que se abrió, reabre el paquete generado y solo entonces escribe al destino SAF diferente. Si la exportación falla, el destino recién creado podría quedar vacío o incompleto; el original no se modifica. Los cambios sin guardar todavía son volátiles.
- Protege fórmulas y sus rangos, celdas combinadas, hojas protegidas, tablas estructuradas, texto enriquecido, metadatos complejos, tipos no admitidos y paquetes firmados o con macros. No agrega celdas nuevas, no edita ODS, no reproduce formatos visuales ni recalcula. Los valores de fórmulas almacenados pueden permanecer desactualizados hasta un recálculo externo.
- ZIP y XML acotados, sin resolución de vínculos externos. No incorpora dependencias ni altera la firma, permisos o identificador Android.

## Evidencias locales
Tres grupos de pruebas JVM: edición y reapertura de paquetes XLSX con relaciones no numéricas, estilos, fórmulas y partes binarias; rechazo de fórmulas, texto enriquecido, celdas combinadas/ausentes, hojas protegidas, valores inválidos y paquetes firmados; SHA-256 de la copia temporal. Las tres finalizaron correctamente usando el compilador Java 21 con objetivo Java 17. Se incorporan como pruebas JUnit de CI.
Adicionalmente, se editaron dos XLSX generados independientemente con openpyxl y XlsxWriter, reemplazando texto y número, y se reabrieron con openpyxl. Se verificaron los valores nuevos, la fórmula intacta, la segunda hoja y la solicitud de recálculo. No valida la interfaz física.

## Aceptación pendiente
Motorola Android 12: abrir XLSX desde SAF, editar dos hojas, guardar copia, volver a abrir en ECOOffice y LibreOffice; probar errores/cancelación, cambio del original, archivos grandes, zoom y modo avión. El APK alfa solo se publicará si pasan las pruebas y la firma registrada. No se considera una suite estable por compilación exitosa.
