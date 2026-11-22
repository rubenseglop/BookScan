# BookScan

Aplicación Android para fotografiar la portada de un libro, reconocer el texto con ML Kit y localizar coincidencias en el catálogo web de ePubLibre.

## Uso
1. Pulsa **Fotografiar libro**.
2. La cámara captura la portada y el reconocimiento OCR propone el texto detectado.
3. Corrige el título/autor si hace falta.
4. Pulsa **Buscar en ePubLibre** para abrir resultados web restringidos al catálogo.

La app no descarga libros ni automatiza el acceso a cuentas: abre resultados web para que puedas comprobar la ficha y las condiciones del sitio.

## Compilación
GitHub Actions compila `app-debug.apk` en cada push a `main`. Las etiquetas `v*` publican una Release con la APK.

## Firma
Se conserva el certificado de desarrollo compartido con las otras aplicaciones del usuario para permitir instalar actualizaciones sobre la versión anterior. No sustituir `app/debug.keystore`.
