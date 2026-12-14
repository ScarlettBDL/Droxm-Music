# Droxm Music

Reproductor para Android (Kotlin, Compose, Media3). Android 8.0 o superior.

## Funciones

- Biblioteca local desde MediaStore, con carátulas y búsqueda.
- Páginas de artista con botones de reproducir y aleatorio.
- Playlists y álbumes con barra de acciones: agregar, aleatorio, reproducir, buscar en
  la lista y más (reproducir después, agregar a la cola, descargar todo, por artista,
  por álbum o eligiendo canciones).
- Menú por canción (también manteniendo apretado) y gestos: deslizar el mini
  reproductor o la carátula cambia de tema; deslizar el mini hacia arriba lo abre.
- Búsqueda online (catálogo de YouTube Music) y reproducción **dentro de la app**:
  tocar un resultado ya no abre YouTube Music.
- Descarga de los resultados online a `Music/Droxm`, con título, artista, álbum y
  carátula incrustados en el archivo.
- Cola de descargas en segundo plano con notificación y progreso.
- Inicio de sesión con WebView para usar la cuenta en búsquedas y reproducción.
- App en español, inglés y portugués (Ajustes → Idioma).
- Favoritos, mini player, reproductor completo (seek, aleatorio, repetir) y
  reproducción en segundo plano con controles en la notificación.

## Búsqueda online y descargas

La búsqueda usa InnerTube (la API interna de YouTube Music). Al tocar una
canción, la app resuelve el audio con varios clientes de InnerTube y lo
reproduce con ExoPlayer; el resolutor se reutiliza para descargar.

- Los archivos van a `Music/Droxm`.
- En Android 10+ se escribe por MediaStore; en Android 8–9 se pide permiso de
  escritura y se usa la carpeta pública.
- Se prefiere M4A (AAC) por compatibilidad y porque el etiquetado lo entiende;
  si no hay, se usa WebM/Opus.
- Lo ya descargado se recuerda en preferencias y no se baja dos veces.
- La cola vive en memoria: si el sistema mata el proceso, lo pendiente se pierde,
  pero los archivos ya escritos quedan.

No se incluyen las descargas segmentadas DASH/HLS ni la sincronización de
playlists del proyecto original: el resolutor elige audio progresivo.

## Compilar

El workflow `Build APK` genera el artefacto `droxm-music-release` (APK release
con R8). Localmente: `gradle :app:assembleRelease`.

## Firma

`keystore/***REMOVIDO***` es una clave **temporal**. Como el repo es público,
cualquiera puede firmar con ella: hay que reemplazarla antes de distribuir la app.
Al cambiarla, Android pedirá desinstalar la versión anterior.

## Estructura

- `data/Library.kt`: escaneo y favoritos.
- `data/YouTubeMusic.kt`: búsqueda en InnerTube.
- `data/StreamResolver.kt`: `videoId` → URL de audio reproducible/descargable.
- `data/Downloads.kt`: cola, progreso y registro de descargas.
- `download/`: descarga por rangos, escritura en `Music/Droxm` y etiquetado
  MP4/WebM/FLAC.
- `playback/PlaybackService.kt`: ExoPlayer, MediaSession y resolución de la URL
  al momento de pedir los bytes.
- `playback/DownloadService.kt`: servicio en primer plano de las descargas.
- `MusicViewModel.kt`: estado, cola, búsqueda, sesión y descargas.
- `ui/`: pantallas y componentes.

## Créditos y licencia

El sistema de descargas (descarga por rangos, escritura en el almacenamiento y
etiquetado de MP4/WebM/FLAC) y el inicio de sesión con WebView provienen de
[BitChord](https://github.com/kushagrasinghx/BitChord), commit
`21356206de5594ca0bdaf4680ca2db68a2287729` (v1.9.2), GPL-3.0. El código se ha
adaptado a la estructura y los tipos de esta app.

Este proyecto se distribuye bajo **GPL-3.0**; ver `LICENSE`. Cualquier versión
derivada debe mantenerse bajo la misma licencia y conservar la atribución.
