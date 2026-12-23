# Navega360 Android — edición 100% sin internet

Esta versión del APK **abre automáticamente el recorrido del teatro, sin mostrar ningún campo para escribir enlaces**, y contiene todas las fotografías, los hotspots, la música y el visor dentro del instalador. La aplicación no necesita datos móviles ni Wi-Fi para visitar el recorrido.

**IMPORTANTE: el código fuente incluido es un PROYECTO PARA COMPILAR, no un APK listo para instalar.** Para crear el APK real necesitamos incorporar el ZIP exportado por **Navega360 Studio V4.8 → Publicar gratis**. El ZIP de código del editor NO es el ZIP del recorrido; tampoco sirven solo la URL de Cloudflare o una carpeta sin las imágenes.

## Forma más sencilla: GitHub Actions sin subir fotos grandes al repositorio

1. En tu navegador, abre el editor Navega360 con tus escenas y pulsa **Publicar gratis**. Descarga el ZIP que contiene `index.html`, `tour.json`, `viewer.js`, `viewer.css` y la carpeta `assets`. Es el mismo que subiste a Cloudflare Pages. **Guarda una copia de seguridad.**
2. Descomprime **este proyecto Android** y reemplaza con sus archivos los de tu repositorio Android actual. Asegúrate de incluir `tools/preparar_recorrido.py` y `.github/workflows/compilar-apk.yml`. No tienes que eliminar el repositorio.
3. En el repositorio de GitHub, entra a **Releases → Draft a new release**. En *Choose a tag* escribe `recorrido-offline-v1` y crea la etiqueta. Pon como título `Contenido offline de Navega360`.
4. **Adjunta el ZIP del recorrido exportado por Navega360** como un archivo de la publicación. Antes de subirlo, cámbiale el nombre a `recorrido.zip` (solo el nombre). Pulsa **Publish release**. Esto permite subir un ZIP grande como archivo adjunto al Release en lugar de subirlo al repositorio normal.
5. En **Actions → Compilar Navega360 OFFLINE → Run workflow**, deja `release_tag = recorrido-offline-v1` y ejecútalo. GitHub descargará ese ZIP, preparará las bibliotecas locales, copiará las fotografías y compilará el APK.
6. Si todo termina en verde, descarga el artefacto **Navega360-Offline-APK** y extrae `app-debug.apk`. Instálalo en Android y prueba con modo avión activado.

**No subas** el ZIP de recorrido como commit normal: podría rebasar el límite de 25 MiB del navegador de GitHub. En cambio los *Release assets* admiten archivos individuales de hasta 2 GiB (ver documentación GitHub).

## Si prefieres preparar el recorrido en tu computadora

- Coloca el ZIP del recorrido en la computadora.
- Descarga previamente los archivos oficiales `pannellum.js` y `pannellum.css` de Pannellum 2.5.7 dentro de `app/src/main/assets/tour/vendor/`.
- Ejecuta `python tools/preparar_recorrido.py RUTA/recorrido.zip`.
- Abre el proyecto en Android Studio y compílalo (o compila con Gradle si ya tienes Android SDK).

## ¿Por qué ahora sí funciona sin internet?

- `MainActivity.java` abre automáticamente `https://appassets.androidplatform.net/assets/tour/index.html`, que se sirve localmente desde el APK usando `WebViewAssetLoader`.
- `tools/preparar_recorrido.py` copia las fotos, música, íconos, JSON y archivos HTML/CSS/JavaScript al proyecto Android.
- Pannellum (el motor de fotografías 360°) se incorpora dentro del APK, no se descarga de un CDN cuando el visitante abre la aplicación.
- La app no declara permiso `INTERNET`; si una fotografía o archivo está fuera del paquete, **NO se podrá descargar**. El importador verifica los recursos antes de compilar.

## Límites y advertencias

- **Facebook y Google Maps:** sus hotspots siguen presentes, pero abrir esas páginas requiere internet. Todo el recorrido local, la música y los puntos que cambian escenas funcionan sin red.
- El tamaño del APK incluirá **todas las fotografías y audio**; puede ser grande. Publica antes en modo **Rápido** si tienes muchas panorámicas.
- Si cambias fotos, hotspots o música, debes generar un ZIP nuevo y recompilar la app. Actualizar Cloudflare **no cambia automáticamente un APK offline**.
- Un APK `debug` compilado en una ejecución distinta podría usar otra firma. Si Android no permite actualizar la app anterior, desinstala primero la versión previa (y conserva tus respaldos).
- El audio automático depende de las políticas de reproducción de Android WebView. Incluimos la configuración para intentarlo sin pulsaciones; si un dispositivo no lo permite, se puede activar con el botón de música del visor.
- Si el repositorio es **público**, el archivo de Release con tus fotos también será público. Asegúrate de contar con permiso para distribuir las imágenes y la música.

## Esquema

```
Navega360 Studio → ZIP exportado con las fotos → GitHub Release (recorrido.zip)
     → GitHub Actions: copia contenido y descarga Pannellum durante la compilación
     → APK con todos los archivos → Visita sin internet.
```

### Tecnologías

Android Java + WebView + AndroidX WebKit / WebViewAssetLoader; Pannellum 2.5.7; HTML5, CSS, JavaScript; GitHub Actions y Gradle.
