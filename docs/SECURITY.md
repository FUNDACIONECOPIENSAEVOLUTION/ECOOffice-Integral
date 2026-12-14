# Seguridad y permisos
- La versión inicial NO solicita permiso de almacenamiento global, cámara, micrófono, accesibilidad, administración ni instalación de paquetes.
- Android Storage Access Framework concede acceso al archivo escogido expresamente por la persona usuaria.
- Los documentos se procesan localmente.
- El APK de pruebas es firmado por la herramienta de Android con clave de depuración, no sirve para publicar en Play Store.
- No incorporar claves privadas, credenciales o contraseñas al repositorio.
- Antes de producción: firmas reproducibles, política de actualizaciones, pruebas en dispositivo y auditorías de seguridad.
