# V42 — Orden real y texto en presentaciones
## Implementación
El lector PPTX usa `ppt/presentation.xml` y sus relaciones internas para mostrar las diapositivas en el orden de presentación (no por nombre numérico de la parte ZIP). Omite las partes no referenciadas y admite relaciones internas absolutas y relativas simples. Paquetes incompletos sin presentation.xml conservan la vista numérica anterior. Las relaciones externas, rutas inseguras, referencias ausentes o duplicadas no se resuelven.
 
En ODP interpreta espacios explícitos (`text:s`), tabulaciones y saltos de línea, y muestra páginas vacías. En PPTX conserva los saltos explícitos. La lectura sigue siendo local, hasta 200 diapositivas, 100.000 caracteres por diapositiva, 8 MiB por XML, 64 MiB ZIP descomprimido y 4096 entradas. Bloquea DTD/entidades y resolución externa, partes duplicadas y profundidad XML excesiva.
 
## Pruebas efectuadas
- `SlidesPreviewFixtures`: compilación Java 21 con nivel fuente/destino 17 y ejecución directa de 3 grupos, aprobados: orden real y fallback; relaciones inseguras/ausentes/duplicadas y DTD; ODP con espacios, tabulación, salto de línea y página vacía. Las tres pruebas JUnit usan las mismas funciones.
- Archivo PPTX real generado con python-pptx; diapositivas Primera, Segunda, Tercera, reordenadas Tercera, Primera, Segunda. Reapertura independiente con python-pptx y lectura del nuevo motor Java confirmaron el orden exacto.
- Las pruebas Kotlin de lector PPTX previamente existentes se conservan e invocan el nuevo motor.
 
## Límites y aceptación
Vista de texto sin imágenes, formas, tamaños, gráficos, fuentes, notas distinguidas, transiciones, orden de presentación personalizada, reproducción fiel ni edición PPTX/ODP. No sustituye un motor de renderizado completo. Pendiente: comprobar interfaz Android, accesibilidad y aceptación física.
