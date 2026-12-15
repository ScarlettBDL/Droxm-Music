# Cambios

## 1.0 — 2026-12-15

Primera versión publicada.

### Letras
- Fuentes nuevas: **lrc.red**, **BiniLyrics**, **Unison** y **Genius**, además de las que ya estaban (Better Lyrics, LyricsPlus, YouTube, Kugou y LRCLIB).
- **Portato** implementado (formato QRC); queda oculto hasta configurar una clave de su API.
- Si una letra llega sin tiempos (TTML sin sincronizar), se muestra como texto en lugar de perderse.
- El orden de las fuentes se elige desde Ajustes.

### Primeros pasos
- **Pantalla de bienvenida** con los permisos de segundo plano y notificaciones, y el inicio de sesión.
- **Aviso de versiones nuevas** consultando los releases de GitHub, con opción de recordar más tarde y de buscar a mano desde Ajustes.

### Aspecto
- **Ícono nuevo**: auriculares con anillos, adaptativo y con versión monocromática.
- **10 idiomas** completos: español, inglés, portugués, francés, alemán, italiano, japonés, hindi, indonesio y chino (simplificado). Los tests fallan si falta una traducción.

### Reproductor y descargas
- Cola, aleatorio, repetir, favoritos y controles en la notificación.
- Crossfade, temporizador de apagado y salto de silencios.
- Descargas con etiquetado MP4, WebM y FLAC en `Music/Droxm`, modo offline y caché.
- Widgets de reproductor y de playlist, y accesos directos a listas.
- Varias cuentas de YouTube Music con cambio rápido.

### Base
- Kotlin + Jetpack Compose, Media3 (ExoPlayer y MediaSession), Coil y OkHttp.
- Android 8.0 (API 26) o superior.
