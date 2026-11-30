# Droxm Music

Reproductor local para Android (Kotlin, Compose, Media3). Android 8.0 o superior.

- Biblioteca desde MediaStore, con carátulas y búsqueda
- Favoritos
- Mini player y reproductor completo (seek, aleatorio, repetir)
- Reproducción en segundo plano con controles en la notificación

## Compilar
El workflow `Build APK`
genera el artefacto `droxm-music-release` (APK release con R8).
Localmente: `gradle :app:assembleRelease`.

## Firma
`keystore/droxm-temp.p12` es una clave **temporal**. Como el repo es público,
cualquiera puede firmar con ella: hay que reemplazarla antes de distribuir la app.
Al cambiarla, Android pedirá desinstalar la versión anterior.

## Estructura
- `data/Library.kt`: escaneo y favoritos
- `playback/PlaybackService.kt`: ExoPlayer y MediaSession
- `MusicViewModel.kt`: estado y control del reproductor
- `ui/`: pantallas y componentes
