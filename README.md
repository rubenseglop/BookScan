# BookScan

Aplicación Android para fotografiar portadas de libros, reconocer texto y facilitar la búsqueda de títulos y autores en el catálogo web de ePubLibre.

## Cómo se utiliza
1. Pulsa **Fotografiar libro**.
2. Captura la portada.
3. La aplicación utiliza OCR para proponer el texto detectado.
4. Revisa y corrige el título o el autor si es necesario.
5. Pulsa **Buscar en ePubLibre** para consultar los resultados.

La aplicación abre resultados web para que puedas revisar las fichas y las condiciones del sitio. No descarga libros ni automatiza el acceso a cuentas.

## Requisitos y privacidad
- Android 10 (API 29) o posterior.
- Reconocimiento de texto en el dispositivo mediante ML Kit.
- La cámara se utiliza para capturar la portada.
- No necesitas una cuenta propia de BookScan.

## Descargar
Versión estable: **1.2.3**. [Descargar desde GitHub Releases](https://github.com/rubenseglop/BookScan/releases).

## Actualizaciones
BookScan comprueba si hay una versión estable más reciente en GitHub Releases. Cuando la encuentra, permite descargar el APK y abrir el instalador de Android. La instalación requiere confirmación del usuario.

GitHub Actions compila y publica las versiones firmadas al actualizar el proyecto en main. Incrementa versionCode y versionName en app/build.gradle.kts para cada lanzamiento.

## Firma de publicación
BookScan utiliza el certificado maestro común de las nueve aplicaciones Android. GitHub Actions obtiene la clave desde SIGNING_KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS y KEY_PASSWORD. No guardes el keystore ni contraseñas en el repositorio. La continuidad del certificado es necesaria para instalar futuras actualizaciones.

## Compilar
Con JDK 17, Android SDK y Gradle:

~~~bash
gradle :app:assembleDebug
~~~

APK de depuración: app/build/outputs/apk/debug/app-debug.apk.

## Licencia

Este proyecto se distribuye bajo la **Apache License 2.0**. Consulta el archivo [LICENSE](LICENSE) para ver el texto completo.

Copyright 2026 rubenseglop.
