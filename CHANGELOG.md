# Cambios

## 1.1 — 2026-12-17

### Reproductor y notificaciones
- **Reanudar desde la tarjeta de Android** con la app cerrada: el servicio pasa a `MediaLibraryService`, se declara `MediaButtonReceiver` y la posición se guarda al pausar.
- La notificación de retomar vuelve a la **última cola** en vez de desaparecer.
- Si el sistema mata el proceso mientras sonaba, al reiniciar **retoma solo la música**: la cola y la posición se guardan cada 10 segundos y se anota si estaba sonando.
- Sin letra, los **controles del reproductor ya no se esconden**.

### Letras
- **Coros**: las sílabas marcadas como fondo se muestran bajo la línea principal, solo mientras suenan, y las líneas que suenan a la vez que la anterior se muestran juntas.
- **Puntitos** en los silencios largos.

### Integración con Android
- **Abrir links de YouTube Music** por toque o por Compartir: los temas suenan y las playlists, álbumes y artistas abren su página.
- **Ecualizador del teléfono**: sesión de audio fija y anunciada para que se enganchen el ecualizador y Dolby Atmos.

### Biblioteca y me gusta
- El **corazón** de un tema online da o saca el me gusta en la cuenta, y los corazones se sincronizan con la lista.
- Se quita el texto automático de "Música que te gusta".
- La **Biblioteca** deja de repetir botones y el **historial** aparece en Inicio.
- **Menos memoria**: el WebView del PoToken se libera cuando está inactivo y la caché de carátulas se suelta cuando la app queda oculta.

## 1.0 — 2026-12-15

Primera versión pública.

### Escuchar
- Inicio, Explorar y búsqueda con el catálogo real de YouTube Music: canciones, álbumes, playlists y artistas.
- Tu biblioteca de la cuenta (playlists, álbumes y artistas) y tu música local en una sección aparte.
- Reproductor completo: cola, aleatorio, repetir, favoritos y controles en la notificación.
- **Transición suave** (crossfade) configurable entre canciones, **temporizador de apagado**, control de velocidad y **salto de silencios**.
- **Reproducción infinita**: al terminar la cola sigue con música del teléfono.
- Varias cuentas de YouTube Music con cambio rápido entre ellas.
- Opción para ocultar los estantes de videos musicales.
- Sigue sonando en segundo plano, con permiso de batería sin límites.

### Letras
- Fuentes nuevas: **lrc.red**, **BiniLyrics**, **Unison** y **Genius**, además de Better Lyrics, LyricsPlus, YouTube, YouTube Music, Kugou y LRCLIB.
- Orden de prioridad configurable y opción de **preferir la sincronización por palabra**.
- **Portato** implementado (formato QRC); queda oculto hasta configurar una clave de su API.
- Si una letra llega sin tiempos (TTML sin sincronizar), se muestra como texto en lugar de perderse.
- Aviso de privacidad: al ver una letra se envían el título y el artista a las fuentes activas.

### Descargas y sin internet
- Descarga canciones, playlists o álbumes: todas, de un artista, de un álbum o eligiendo una por una.
- Los archivos se guardan en `Music/Droxm` con título, artista, álbum y carátula, en MP4, WebM y FLAC.
- Opción de **descargar solo con wifi** y marca ✓ en las canciones ya descargadas.
- **Modo offline**: la sección *Offline* muestra lo descargado y lo guardado en caché, y suena sin conexión.

### Widgets y accesos directos
- **Widget del reproductor** con estilo vidrio líquido: carátula, anterior, reproducir, siguiente, aleatorio y me gusta.
- **Widget de playlist** para cualquiera de tus playlists, álbumes, favoritos o descargas: un toque y suena.
- Acceso directo a una playlist en la pantalla de inicio.

### Listas
- Playlists propias: crear, renombrar, reordenar, exportar e importar (TXT o CSV).
- Barra de acciones en cada playlist o álbum: agregar, aleatorio, reproducir, buscar dentro de la lista y más.
- Menú por canción (también manteniendo apretado) y gestos en el mini reproductor.

### Personalización
- Interfaz de **vidrio líquido**, con color de acento y fondo del reproductor a elección.
- Carátula en alta calidad y vibración al mantener apretada una canción.
- **10 idiomas**: español, English, Português, Français, Deutsch, Italiano, हिन्दी, Bahasa Indonesia, 日本語 y 中文（简体）.
- **Ícono nuevo**: auriculares con anillos, adaptativo y con versión monocromática.

### Primeros pasos y ajustes
- **Pantalla de bienvenida** que guía con los permisos de segundo plano y notificaciones, y con el inicio de sesión.
- **Aviso de versiones nuevas** desde GitHub (cada 6 horas), con las novedades, opción de recordar más tarde y búsqueda manual desde Ajustes.
- Borrar historial de reproducción y búsquedas recientes.
- Vaciar la caché de imágenes y catálogo.
- Compartir y reiniciar el registro de reproducción para revisar fallos.

### Base
- Kotlin + Jetpack Compose, Media3 (ExoPlayer y MediaSession), Coil y OkHttp.
- Android 8.0 (API 26) o superior.
- Licencia GPL-3.0, con partes adaptadas de BitChord.
