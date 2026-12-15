<div align="center">

<img src="docs/logo.png" alt="Droxm Music" width="180" />

# Droxm Music

**Tu YouTube Music en Android, con descargas, letras, modo offline y widgets.**

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Licencia GPL-3.0](https://img.shields.io/badge/licencia-GPL--3.0-blue)
![10 idiomas](https://img.shields.io/badge/idiomas-10-orange)

[**Descargar la última versión**](https://github.com/ScarlettBDL/Droxm-Music/releases/latest)

</div>

---

## ✨ Qué tiene

### 🎧 Escuchar
- Inicio, explorar y búsqueda con el catálogo real de YouTube Music: canciones, álbumes, playlists y artistas.
- Tu biblioteca de la cuenta (playlists, álbumes y artistas) y tu música local en una sección aparte.
- Reproductor completo con cola, aleatorio, repetir, favoritos y controles en la notificación.
- **Letras sincronizadas** de varias fuentes, con el orden que prefieras.
- **Transición suave** (crossfade) entre canciones, temporizador de apagado y salto de silencios.
- Varias cuentas de YouTube Music y cambio rápido entre ellas.

### ⬇️ Descargar y escuchar sin internet
- Descarga canciones, playlists o álbumes: todas, de un artista, de un álbum o eligiendo una por una.
- Los archivos se guardan en `Music/Droxm` con título, artista, álbum y carátula.
- **Modo offline:** la sección *Offline* muestra lo descargado y lo guardado en caché, y suena sin conexión.
- Opción para descargar solo con wifi y marca ✓ en las canciones ya descargadas.

### 🧩 Widgets y accesos directos
- **Widget del reproductor** con estilo vidrio líquido: carátula, anterior, reproducir, siguiente, aleatorio y me gusta.
- **Widget de playlist** para cualquiera de tus playlists, álbumes, favoritos o descargas: un toque y suena.
- Acceso directo a una playlist en la pantalla de inicio.

### 🗂️ Tus listas
- Playlists propias: crear, renombrar, reordenar, exportar e importar (TXT o CSV).
- Barra de acciones en cada playlist o álbum: agregar, aleatorio, reproducir, buscar dentro de la lista y más.
- Menú por canción (también manteniendo apretado) y gestos en el mini reproductor.

### 🎨 A tu gusto
- Interfaz de vidrio líquido, con color de acento y fondo del reproductor a elección.
- **10 idiomas:** español, English, Português, Français, Deutsch, Italiano, हिन्दी, Bahasa Indonesia, 日本語 y 中文.
- Pantalla de bienvenida que te guía con los permisos y el inicio de sesión.
- **Avisos de actualización:** al abrir la app mira el último release de GitHub (cada 6 horas) y te cuenta las novedades.

---

## 📲 Instalación

1. Descargá el APK desde [Releases](https://github.com/ScarlettBDL/Droxm-Music/releases/latest).
2. Abrilo y permití instalar apps de esta fuente si Android lo pide.
3. Al iniciar, seguí la bienvenida: segundo plano, notificaciones e inicio de sesión.

> **Necesitás una cuenta de YouTube Music.** Sin iniciar sesión, la reproducción falla.

Requiere **Android 8.0 (API 26)** o superior.

---

## ⚠️ Aviso

Droxm Music **no está afiliada a YouTube ni a Google**. Usa la API interna de YouTube Music (InnerTube), que no es oficial y puede cambiar sin aviso: si algo deja de funcionar de un día para el otro, probablemente sea eso. Usala con tu propia cuenta y respetá los términos de los servicios que uses.

---

## 🛠️ Para desarrolladores

Kotlin, Jetpack Compose, Media3 (ExoPlayer y MediaSession), Coil y OkHttp. `minSdk` 26, `targetSdk` 35.

```bash
gradle :app:assembleRelease   # APK en app/build/outputs/apk/release/
gradle :app:testDebugUnitTest # tests
```

El workflow **Build APK** compila en cada push y sube el APK como artefacto; **Tests** corre las pruebas unitarias.

### Firma

Sin secretos configurados se firma con `keystore/***REMOVIDO***`, una clave **temporal y pública** solo para que compile. Para distribuir hay que cargar en el repo estos secretos de GitHub:

| Secreto | Contenido |
| --- | --- |
| `KEYSTORE_BASE64` | El keystore propio, en base64 |
| `KEYSTORE_PASSWORD` | Contraseña del keystore |
| `KEY_ALIAS` | Alias de la clave (opcional: usa el primero que haya) |
| `KEY_PASSWORD` | Contraseña de la clave (opcional) |

Cambiar de clave obliga a desinstalar la versión anterior, así que conviene fijarla antes del primer release.

### Estructura

| Carpeta | Qué hace |
| --- | --- |
| `data/` | Catálogo de YouTube Music, resolución de audio, biblioteca, listas y descargas |
| `data/lyrics/` | Fuentes y formatos de letras |
| `download/` | Descarga por rangos, escritura en `Music/Droxm` y etiquetado MP4, WebM y FLAC |
| `playback/` | ExoPlayer, MediaSession, caché, crossfade y servicio de descargas |
| `widget/` | Widgets, selector de playlists y accesos directos |
| `update/` | Aviso de nuevas versiones |
| `i18n/` | Traducciones (`tr("texto en español")`) |
| `ui/` | Pantallas y componentes |

Para sumar un idioma: crear su mapa en `i18n/`, registrarlo en `I18n.LANGUAGES` y `I18n.TABLES`. Los tests fallan si falta alguna traducción.

### Publicar una versión

1. Subir `versionName` y `versionCode` en `app/build.gradle.kts`.
2. Crear un release en GitHub con un tag tipo `v1.0.1`, notas de cambios y el APK adjunto.

La app compara el tag con la versión instalada, así que el tag tiene que ser numérico.

---

## 🙏 Créditos y licencia

El sistema de descargas (por rangos, escritura en el almacenamiento y etiquetado de MP4, WebM y FLAC), el inicio de sesión con WebView y el catálogo parten de [BitChord](https://github.com/kushagrasinghx/BitChord) (GPL-3.0), adaptados a esta app.

Distribuido bajo **GPL-3.0**; ver [`LICENSE`](LICENSE). Las versiones derivadas deben mantener la misma licencia y conservar la atribución.
