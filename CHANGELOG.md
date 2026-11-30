# Changelog — sofi-fy

Cliente de música autoalojada (Subsonic / Navidrome / Jellyfin / local).
Formato resumido por release; el detalle de cada tarea vive en el backlog
del proyecto (Obsidian `17_REFACTOR_BACKLOG`).

## v1.2.21 — 2026-11-30

- **Fase F · Widget: fixes de actualización.** Mejoras针对 los 4 síntomas históricos:
  - **Play/pause responde al instante:** `PlayPaintAction` fuerza `update(id)+updateAll`
    directo sin pasar por el coalescer de `WidgetRefresher`.
  - **Siguiente/anterior inmediatos:** `NextAction`/`PreviousAction` usan
    `WidgetRefresher.forceRepaint()` para repintar sin espera.
  - **Carátula sin pegamento:** `ArtworkCache.artworkOrLoad()` carga síncrona la
    primera vez (placeholder + carga async + repintado posterior).
  - **Progreso más fluido:** muestreo de posición reducido de 10 s a 5 s.

## v1.2.20 — 2026-11-30

- **Fase E · Guardas offline.** Todas las operaciones de red fallan rápido y limpio en
  modo offline en lugar de esperar timeouts:
  - **Reproducción:** sin copia local + offline → `Resolution.Failure("Sin conexión y sin copia
    local")` en vez de un toque muerto.
  - **Sync:** `syncProvider`/`syncAll` y el botón «Sincronizar» de Settings devuelven
    «Sin conexión» inmediato.
  - **Administración:** `refresh()` y `startScan()` no llaman al servidor offline.
  - **Letras:** las cacheadas siguen funcionando; las no cacheadas fallan rápido.
  - **Caché automática:** `cacheAfterPlay` no crea filas `PENDING` fantasma offline.
  - **Scrobble/reportes:** no-ops offline.

## v1.2.19 — 2026-11-30

- **Fase D · Switch de modo offline en Settings.** Nueva sección «Conexión» antes de
  Servidores con switch y subtítulo dinámico (auto / manual / normal).
- **Fase D · Toggle rápido en Home.** Icono Cloud/CloudOff a la izquierda del de búsqueda;
  banner `OfflineNotice` y tarjeta vacía cuando hay modo offline activo.
- **Fix My Library tapado.** `bottomPadding` en la grid de categorías para que el
  mini-player no tape las cards de Listas/Bibliotecas.

## v1.2.18 — 2026-11-29

- **Badges diferenciados PERMANENT/CACHE.** Canciones en caché inteligente muestran ⚡ ámbar;
  las permanentes muestran ✓ verde. Aplicado en Home, Library y Playlists.
- **Fix filtros Downloads.** Los chips Todo/Descargas/Caché ya no se atoran (estado con `remember`).
- **Fix icono duplicado.** PERMANENT usa `DownloadDone`, CACHE usa `Bolt` — antes ambos eran rayo.
- **Gap badge/duración.** Espacio añadido entre el badge y el tiempo de la canción.
- **Error Snackbar visible.** Padding inferior para que no quede oculto por el mini-player/menú.
- **D1: Gestión desde Settings.** Fila «Gestionar descargas» con chevron → pantalla Descargas.
- **D2: Botón dinámico de álbum.** NONE → «Descargar»; PARTIAL → «Descargar (x/y)»;
  FULL → ✓ con confirmación para eliminar la copia local (`removeAlbum`).

## v1.2.17 — 2026-11-29

- **Fase A · Descargas separadas (permanente vs caché).** `DownloadsScreen` gana
  chips de filtro (Todo / Descargas / Caché) y estados vacíos por filtro; la
  acción «Conservar para siempre» de una fila cacheada deja de compartir icono
  con el estado de caché.
- **Fase A · Badges D3.** `downloadedAlbumIds` y `downloadStatuses` solo
  consideran `PERMANENT + COMPLETED`: una canción solo cacheada ya no pinta el
  badge de «descargado» en Biblioteca/Home/Playlists; sigue apareciendo en
  Descargas → Caché.
- **Fase B · Carátulas offline persistentes.** Al completar una descarga se
  guarda una copia explícita de la carátula en `filesDir/offline_art`
  (`sha256` de la clave estable, escritura atómica); `CoverImage` y el widget
  la prefieren (local-first) para que el arte se vea sin red aunque el
  `DiskCache` de Coil se haya evictado o limpiado.
- **Fase B · Backfill.** `ArtworkBackfillWorker` (one-shot, `KEEP`) rellena la
  carátula de las descargas existentes; se programa desde `MusicApplication`.

## v1.2.16 — 2026-11-28

- **Widget: marcador de favoritos eliminado.** Quedan solo Anterior, Play/Pausa
  y Siguiente (minimalismo pedido por el usuario; menos elementos en el RemoteViews
  y menos lógica de estado).
- **Widget: botones más grandes.** Anterior/Siguiente a 36 dp (compacto) / 46 dp
  (4×2); Play/Pausa a 44 dp (compacto) / 52 dp (4×2).
- **Widget: escalado proporcional.** Los elementos (carátula + botones) escalan con
  el tamaño real del widget (`scale` derivado de `LocalSize`); si el widget crece,
  crecen los elementos.

## v1.2.15 — 2026-11-28

- **Widget: botones más grandes.** Tras quitar Aleatorio/Repetir quedan solo
  Anterior, Play/Pausa, Siguiente y Favorito; todos a su vez mayor (mínimo
  legible en pantalla pequeña): Anterior/Siguiente/Favorito a 30 dp (compacto,
  4×1) y a **42 dp** (4×2); Play/Pausa a **36 dp** (compacto, 4×1) y a **48 dp**
  (4×2).
- **Widget: siguiente/anterior reproducen inmediato.** Si está en pausa,
  Anterior/Siguiente arrancan la pista nueva al instante (`holder.play()` tras
  el salto), sin esperar a que el usuario pulse play.
- **Widget: catch-up al reanudar.** `MusicApplication` implementa
  `ActivityLifecycleCallbacks` y fuerza un repinte del widget al volver a
  `ON_RESUME` (estado vivo del player), cubriendo renders que quedaron a medias
  por Doze/background. El flujo reactivo (nowPlaying/isPlaying/position) se
  mantiene como refuerzo; el repinte por clic en los botones consulta el player
  directamente.

## v1.2.14 — 2026-11-28

- **Widget: sincronización al cambiar de canción.** `WidgetRefresher` ahora
  actualiza por las dos vías en cada refresco: `update(glanceId)` por cada
  instancia y `updateAll()`. Antes solo hacía `updateAll`, y en HwLauncher a
  veces se ignoraba, dejando textos/caratula hasta 30 s desactualizados.
- **Widget: controles simplificados.** Se eliminan Aleatorio y Repetir;
  quedan Anterior, Play/Pausa, Siguiente y Favorito. Sin pantalla de
  configuración al añadir el widget: opciones activadas por defecto.
- **Carátula 192 px.** Carga de Coil alineada al tamaño de display (antes 128).

## v1.2.13 — 2026-11-28

- **Iconos de controles más grandes sin overflow.** Cuentas de ancho para el
  widget real (~315 dp): fijos = padding 6×2 + carátula 72 + spacer 8 +
  controles 184 = **276 dp**, margen de 39 dp. Antes: 272 dp de fijos con
  iconos de 24/26 dp; ahora **Anterior/Siguiente/Aleatorio/Repetir/corazón a
  26 dp y Play a 30 dp** (padding 8→6, spacer 10→8, gaps 8→6). El widget
  sigue dentro del límite de 10 hijos por Row y el 4×2 no se toca
  (36/40 dp).

## v1.2.12 — 2026-11-28

- **Carátula 1:1 (cuadrada), no rectangular.** En v1.2.11 la carátula usaba
  `fillMaxHeight` + ancho fijo y salía estirada. Ahora es un cuadrado de
  72 dp (44 dp en 2×1) centrado verticalmente con `ContentScale.Crop`, y el
  bitmap se genera a 192 px para que salga nítido a ese tamaño.

## v1.2.11 — 2026-11-28

- **Layout: carátula a todo el alto.** La carátula ocupa toda la altura del
  widget a la izquierda (`fillMaxHeight` + ancho fijo de 52 dp). A la
  derecha: título y artista arriba (clicables), un separador blanco al 20 %,
  y los 6 botones al pie de la columna (`Spacer(defaultWeight)` los empuja
  hacia abajo). En 2×1 solo carátula + play + siguiente, centrados.
- `WidgetTitle` vuelve a usar `fillMaxWidth()` (ahora que los textos tienen
  su propia columna ya no empuja a los botones).

## v1.2.10 — 2026-11-28

- **Layout: textos arriba, botones debajo.** Título y artista en la línea
  superior (clicables para abrir la app) y, debajo, una sola fila con la
  carátula y los 6 botones (Anterior, Play/Pausa, Siguiente, Aleatorio,
  Repetir y corazón), agrupados en sub-Rows para respetar el límite de 10
  hijos de Glance. El bloque queda centrado verticalmente con los dos
  `Spacer(defaultWeight)`.

## v1.2.9 — 2026-11-28

- **Causa raíz del widget "sin elementos" y "sin actualizar en tiempo real"**
  (misma causa para ambos síntomas). Logcat del dispositivo:
  `E/GlanceAppWidget: Truncated Row container from 11 to 10 elements` /
  `IllegalArgumentException: Row container cannot have more than 10 elements`.
  Cada `Row` de Glance admite **máximo 10 hijos**; el del compacto tenía 15 →
  se truncaba a 10 (por eso desaparecían Aleatorio, Repetir y el corazón) y la
  excepción **abortaba la sesión de Glance**, de modo que el widget ni siquiera
  se repintaba. Tras el fix, el logcat ya no muestra ningún error de Glance.
- **Layout de controles en dos filas** (petición del usuario): fila 1 =
  Anterior, Play/Pausa, Siguiente; fila 2 = Aleatorio, Repetir y corazón.
  Cada `Row` queda en ≤5 hijos y el principal en 4. Título 15 sp / artista
  12 sp. En 2×1 solo carátula + play + siguiente por falta de espacio.

## v1.2.8 — 2026-11-28

- **Layout del compacto como Huawei Music.** Toda la fila de controles
  visible en 4×1: carátula + título/artista arriba y controles pequeños
  (24–28 dp) con el corazón **al final de la misma fila**. Aleatorio y
  repetir solo en el ancho (360 dp) para no recortar el corazón en 250 dp;
  en 2×1 solo carátula + play + siguiente. Se quitó el `fillMaxWidth()` del
  título, que empujaba la columna y hacía caer el último hijo.
- **Play/pausa ya repinta por las dos vías**: `update(glanceId)` del widget
  concreto y `updateAll` vía `WidgetRefresher`. HwLauncher a veces ignoraba
  una de las dos.
- **Datos de la canción más rápidos.** `WidgetRefresher` serializa los
  `updateAll` con un `Mutex` + flag `dirty` (sin cancelar sesiones de
  Glance, que era la causa de los retrasos) y repinta sin `delay`.
- **Fondo transparente fijo, como Huawei Music.** Se elimina el color de
  acento dinámico del background por completo: `Color(0x66000000)` (~40 %
  negro) y texto blanco fijo. Ya no se calcula `dominantColor`, ni se
  persiste el acento, ni se observa `accentArgb`. El Parcel queda reducido a
  un `ColorProvider`, un bitmap de carátula de 128 px, textos y PendingIntents.
- **Simplificación radical del widget (causa de los retrasos de minutos).**
  `SizeMode.Responsive` de 5 tamaños hacía que Glance generara **5
  RemoteViews distintos por actualización**, cada uno con su bitmap de
  gradiente: el `Parcel` se multiplicaba por 5 y HwLauncher descartaba el
  envío, repintando solo cuando llegaba una actualización más pequeña (de ahí
  los 30 s / minutos y "No se puede mostrar el contenido"). Ahora
  **`SizeMode.Responsive` con 2 tamaños** y **fondo de color sólido**
  en vez de un bitmap de degradado: cero bitmaps de fondo en el Parcel.
- **Cómo lo hacen Spotify / Huawei Music:** un servicio en primer plano llama
  a `updateAppWidget` directamente en el listener de Media3 con un
  RemoteViews minúsculo. `WidgetRefresher` ahora es directo (sin `delay`) y
  serializado sin cancelar sesiones, y las acciones repintan por ambas vías.
- **Corazón siempre visible.** Botones más pequeños (24–28 dp en 4×1, como
  autorizaste): caben carátula 40 dp, título/artista, Anterior, Play/Pausa,
  Siguiente, Aleatorio, Repetir y el corazón al final de la misma fila. En
  250 dp se omiten aleatorio/repetir para no recortar el corazón; en 2×1 solo
  carátula + play + siguiente por falta de espacio.
- Mantenidos: snapshot persistido (`WidgetLastTrack`) para que el widget no
  quede vacío al cerrar la app, caché de carátulas de Coil con clave estable,
  feedback optimista del favorito con rollback, `ReplaceFileCorruptionHandler`
  en los 3 DataStores y `_isPlaying` optimista.

## v1.2.7 — 2026-11-28

- **Feedback optimista del corazón con rollback.** Al pulsar, el icono cambia
  **al instante** y se repinta antes de tocar red; después se llama al backend.
  Si la petición falla, se vuelve al estado anterior (icono + escritura local
  de Room). Causa del fallo silencioso: `MusicProvider.setFavorite` devuelve
  `Result.Error` **sin lanzar**, así que `runCatching` no lo detectaba. Nuevo
  `LibraryRepository.setSongFavoriteWithSync()` inspecciona el `Result` y
  `revertSongFavoriteLocal()` revierte solo Room.
- **El widget ya no queda vacío al cerrar la app.** Un `MediaSession`
  (notificación/lock screen) es un objeto vivo en el mismo proceso; un widget
  lo dibuja otro proceso desde un `RemoteViews`, y al morir la app no queda
  ningún `StateFlow` que leer. Se añade `WidgetLastTrack`: snapshot persistido
  en SharedPreferences con título, artista, carátula y acento, guardado en
  cada refresco y usado por `provideGlance` como fallback. La carátula se
  recupera del disk cache de Coil y, mientras llega, se pinta el placeholder.
- **`WidgetRefresher` sin cancelaciones.** Antes cada `request()` cancelaba la
  corrutina anterior a mitad de `updateAll`, cancelando la sesión de Glance y
  provocando repintados a los 30-35 s. Ahora usa un `Mutex` + flag `dirty`:
  nunca cancela la sesión en curso y hace una pasada extra si llegaron más
  peticiones.
- **Fix del botón "Anterior".** Se había quitado del layout compacto al
  agrandar los botones a 44 dp. Vuelve a estar en 4×1/4×1 ancho (y en 4×2),
  con tamaños adaptativos: 44 dp a 360 dp y 36 dp a 250 dp.
- **Fix del crash al dar play.** Stacktrace (deofuscado con `retrace`):
  `androidx.datastore.core.CorruptionException: Unable to parse preferences
  proto` / `InvalidProtocolBufferException: Protocol message contained an
  invalid tag (zero)`. Un archivo `.preferences_pb` quedó corrupto en el
  dispositivo (proceso matado a mitad de escritura durante las reinstalaciones
  por `adb`), y cualquier lectura de DataStore revienta en un
  `DefaultDispatcher-worker` — justo al iniciar la reproducción.
- Los 3 DataStores (`playback_state`, `app_settings`, `providers`) llevan ahora
  `ReplaceFileCorruptionHandler`: ante un proto inválido se sustituye el
  archivo por preferencias vacías y se registra el evento (`SofiDataStore`),
  en vez de propagar la excepción y tumbar la app.
- **Fix de la carátula que seguía sin aparecer.** Segundo fallo detectado en
  logcat: Coil sirve `Bitmap.Config.HARDWARE` desde sus cachés y
  `getPixel()` lanza `IllegalStateException: pixel access is not supported on
  Config#HARDWARE bitmaps`, abortando `ArtworkCache.load()` (además un bitmap
  HARDWARE no es parcelable hacia RemoteViews). Se copia a `ARGB_8888` antes
  de calcular el acento y guardar.
- **Nota:** si el store corrupto era `providers`, habrá que volver a configurar
  el servidor una vez; las credenciales viven en `CredentialStore`
  (EncryptedSharedPreferences), aparte. En la QA del dispositivo el corrupto
  resultó ser `playback_state`, así que **no se pierde la config del servidor**.

## v1.2.5 — 2026-11-27

- **Causa raíz de la carátula que nunca aparecía.** `buildAuthParams()` de
  Navidrome genera `salt = UUID.randomUUID()` y `token = md5(pwd+salt)` en
  **cada** URL, así que la URL cambia en cada lectura y ninguna caché por URL
  acierta → descargas en bucle y renders a los 30/50 s. `CoverImage` ya lo
  resolvía con `memoryCacheKey`/`diskCacheKey` estables derivados del `id`;
  se exporta `coverArtCacheKey()` y el widget ahora carga las carátulas con
  **Coil**, reutilizando el mismo disk cache de 500 MB de la app.
- **Placeholder de carátula**: siempre se pinta una imagen (real o tonal),
  así el layout es idéntico entre repintados y el corazón/controles nunca
  "desaparecen" ni queda un hueco vacío.
- **Un único `WidgetRefresher` coalescente**: estado, progreso, acciones y fin
  de descarga pasan por un solo `updateAll`, evitando sesiones de Glance que
  se cancelaban entre sí. `provideGlance` ya no hace red ni lanza repintados.
- **Play/pausa optimista en `PlayerHolder.togglePlayPause()`**: el icono ya no
  se queda "pegado" esperando al listener asíncrono de Media3.
- **El fondo ya no captura toques**: se quitó `clickable(openPlayer)` del Box
  raíz; solo la carátula y el bloque de texto abren la app. Un tap al lado de
  un botón ya no lanza la actividad.
- **UI**: botones con área táctil de 44 dp (icono interior ~26 dp), padding
  vertical a 0 dp, eliminado el `Spacer(defaultWeight())` que generaba el
  acolchado en eje Y, barra de progreso integrada en el bloque de texto del
  4×2 para que todo quepa en 110 dp.

## v1.2.4 — 2026-11-27

- **Widget: actualización inmediata de carátula y fondo.** `provideGlance`
  ya no hace red (antes bloqueaba la sesión de Glance y la carátula/fondo
  tardaban ~40 s). La carátula se lee de caché y se descarga en background,
  repintando al terminar. El acento se deriva de la propia carátula en vez de
  `PlayerHolder.accentArgb`, que solo se actualizaba con el reproductor
  abierto.
- **Widget: favorito funcional.** El toggle remoto podía lanzar una excepción
  que un `try/catch` silencioso se tragaba, impidiendo el repintado. Ahora el
  sync se captura por separado, se registra y se aplica un estado optimista
  para que el corazón cambie al instante. Añadido logging (`SofiWidget`).
- **Widget: play/pausa cambia el icono.** `_isPlaying` lo actualiza el
  listener de Media3 de forma asíncrona; el callback espera a ese cambio
  antes de repintar.
- **Widget: feedback de pulsación** mediante un `selector` drawable con estado
  `state_pressed` en todos los botones.
- **Widget UI:** carátula más grande (40/52/72 dp), padding vertical reducido
  (2 dp en 1 fila, 6 dp en 2 filas), más separación entre controles (8–10 dp)
  y gap mayor (18 dp) entre los controles y el corazón. Nuevos tamaños
  responsivos anchos (360 dp) para que los gaps no recorten el título.

## v1.2.3 — 2026-11-27

- **Fix definitivo de "Problema al cargar el widget" al redimensionar.**
  Causa real confirmada en logcat del dispositivo (Huawei / Android 10,
  API 29): `AppWidgetHostView: Error inflating RemoteViews ... Error
  inflating class com.sofi.music.feature.widget.MarqueeTextView`.
  HwLauncher se niega a inflar vistas personalizadas dentro de RemoteViews,
  y el fallo solo aparecía en 4×1/4×2 porque el 2×1 no muestra título.
  Se elimina `MarqueeTextView` + `AndroidRemoteViews` y el título vuelve a
  ser un `Text` nativo de Glance (`TextView` estándar, `maxLines = 1` con
  ellipsis). El marquee infinito no es viable en RemoteViews en este
  launcher; se prioriza que el widget cargue en todos los tamaños.
- **Bitmaps reducidos** para no superar el límite de ~1 MB del Binder al
  actualizar un widget 4×2: gradiente generado a media resolución (el
  ImageView lo escala con `FillBounds`) y carátulas con tope de 128 px.
- **Acciones del widget blindadas** con `try/catch`: una excepción al
  repintar ya no puede tumbar el servicio de reproducción.

## v1.2.2 — 2026-11-27

- **Widget: controles que funcionan de verdad.** Los callbacks de Glance
  corren en `Dispatchers.Default` y Media3 exige el hilo principal, así que
  play/pausa, anterior/siguiente y favorito fallaban con "Player is accessed
  on the wrong thread". Ahora cada acción se ejecuta en el hilo principal y
  restaura la cola persistida si el proceso había muerto.
- **Widget: actualización al cambiar de canción.** El `debounce(400)` de la
  v1.2.0 nunca disparaba porque la posición emite cada 200 ms. Ahora los
  cambios de pista/estado se aplican al instante, el progreso se muestrea
  cada 10 s y la carátula se precarga antes de repintar.
- **Widget: aspecto alineado con la app.** Carátula más grande y redondeada
  (38/42/64 dp), fondo degradado con el color de acento de la carátula y
  esquinas de 8 dp, y título con carrusel infinito (marquee) cuando no cabe.
- **Favoritos con rojo fijo.** El corazón usa `#E63328` en toda la app
  (reproductor, mini reproductor, biblioteca, playlists, álbumes, artistas,
  géneros, pantalla de favoritos y widget) y ya no cambia con el acento.

## v1.2.1 — 2026-11-27

- **Fix widget en tamaños pequeños:** en 2×1 y 4×1 el layout en columna no
  cabía (padding 24 dp + carátula 40 dp en ~50 dp de alto), así que el texto
  y los controles quedaban recortados. Ahora el widget usa `LocalSize`:
  - **2×1:** fila con carátula + play/pausa + siguiente (sin texto por espacio).
  - **4×1:** fila con carátula + título/artista + anterior/play/siguiente + favorito.
  - **4×2:** columna completa con carátula, texto, progreso y los 5 controles.
- Iconos con tamaño explícito y mayor área táctil.

## v1.2.0 — 2026-11-27

Fase 8 (widget) + P1-22:

- **Widget Glance** (`feature:feature-widget`, Glance 1.1.1): 3 tamaños
  responsivos 2×1/4×1/4×2; play/pausa, anterior/siguiente, aleatorio y
  repetir; carátula, título/artista y barra de progreso; corazón de
  favoritos con toggle real y sync al servidor; glass tonal desde el acento
  de la carátula; configuración por widget (carátula/progreso/corazón/
  controles); actualización en tiempo real (debounce 400 ms) y caché en
  memoria de carátulas; tap abre la app.
- **Sincronizar (P1-22):** botón en Settings → Administración que lanza el
  escaneo del servidor (tolerante), sincroniza la biblioteca e invalida la
  caché de letras (memoria + Room), con feedback de estado y reintento.

## v1.1.10 — 2026-11-27

- **Fix Room (P1-15):** `MIGRATION_5_6` registrada en `DatabaseModule` y corregida (PK simple `(artistId)`, columna `isFavorite`, índices `providerId`/`isFavorite`); antes no estaba registrada y un upgrade 5→6 fallaba.
- **Fix DAO:** los 6 métodos de `FollowedArtist` movidos dentro del interface `LibraryDao` (antes eran top-level con `@Query` inerte).
- Incluye además lo de v1.1.9 (kebab del reproductor, menú en «Populares», fix favoritos Navidrome).

## v1.1.9 — 2026-11-27

- **Reproductor ampliado:** el kebab ⋯ junto al rating vuelve a verse y abre el menú (`RatingStars` usaba `fillMaxWidth()` y lo dejaba en 0dp).
- **Artista → «Populares»:** menú contextual con Reproducir, cola, playlist, Descargar, radio, favorito e Ir al álbum/artista.
- **Fix favoritos del servidor:** `NavidromeProvider.getFavoriteIds()` lanzaba `ClassCastException` (`as Set` sobre `toList`) y vaciaba los artistas favoritos tras reinstalar.
- **Fix Room:** migración 5→6 registrada y corregida (PK simple + `isFavorite`); DAO de artistas seguidos movido dentro del interface.

## v1.1.8 — 2026-11-27

- **Rediseño de My Library:** vistas fijas — Pistas solo lista (portada 56dp, corazón y ⋯, «♫ Reproduciendo»), Álbumes grid 2 columnas con borde 6dp, Artistas lista, Playlists grid compacta; sin toggle Grid/Lista.
- **Mini player:** corazón de favorito sin abrir el reproductor ampliado.
- **«♫ Reproduciendo»** en la cola del reproductor, la página de artista y la lista de pistas.

## v1.1.7 — 2026-11-27

- **Base P1-15 (artistas seguidos):** entidad Room `FollowedArtist`, migración 5→6 y DAO. Solo capa de datos: UI de «seguir» y notificaciones pendiente.
- **Keystore de release restaurado:** nueva huella SHA-256 del certificado; desinstalar antes de actualizar desde v1.1.6 o anterior.

## v1.1.6 — 2026-11-26

P1-21 · Calidad/transcodificación y metadatos enriquecidos, más un fix de letras:

- **Calidad de streaming:** selector en Settings → Playback
  (`Original / 320 / 192 / 128 kbps`). Navidrome usa `stream?maxBitRate=&format=`;
  Jellyfin cambia a `stream.mp3?MaxStreamingBitrate=`. Se lee al resolver cada
  URL, así que aplica a la siguiente pista sin reiniciar. **Las descargas no
  se tocan**: siguen con su formato Opus/MP3 propio.
- **Ficha técnica:** acción «Ficha técnica» en el menú del reproductor.
  Consulta `getSong` (Navidrome) o `POST /Items/{id}/PlaybackInfo` (Jellyfin)
  y muestra contenedor, códec, bitrate, muestreo, canales, profundidad, BPM,
  moods y MusicBrainz; cada fila se oculta si el servidor no la expone.
- **Corrección de parseo:** Navidrome devuelve `bitRate`/`samplingRate`
  (antes se leía `bitrate`/`sampleRate` y siempre quedaba vacío).
- **Banners y tema:** en Jellyfin, backdrops reales en la página de artista
  (`BackdropImageTags`) y botón para reproducir el tema del artista
  (`/Items/{id}/ThemeSongs`) cuando existe. Navidrome degrada limpio.
- **Fix letras:** si no hay letras (o falla la consulta) el panel muestra
  **«Aún no tenemos estas letras»** en lugar del loader infinito.
- **Fix navegación en My Library:** el segundo nivel (Géneros, Álbumes,
  Artistas…) ahora se guarda por destino: al volver del detalle de un género,
  álbum o artista se regresa a esa lista, no al landing de «My Library».
- **«Archivos / Compositores» reemplazado:** la tarjeta vacía pasa a
  **«Bibliotecas»**, con las carpetas/vistas reales del servidor
  (`getMusicFolders` / `/UserViews`); elegir una filtra la próxima
  sincronización. «Listas» ahora abre directamente la pantalla de playlists.

## v1.1.5 — 2026-11-26

P1-20 · Administración del servidor, en Settings:

- **Estado del servidor:** nombre/versión reales, usuario y avatar en la nueva
  sección «Administración» (Navidrome y Jellyfin).
- **Escaneo:** estado (`getScanStatus` / tarea programada de Jellyfin) y botón
  «Escanear ahora» cuando el servidor lo expone.
- **Bibliotecas:** selector de carpeta/vista solo si el servidor tiene más de
  una; la selección se aplica en la próxima sincronización de la biblioteca.
- **Enlaces públicos (Subsonic):** crear un enlace de la canción en curso con
  caducidad opcional (1 o 7 días) y revocar los enlaces listados. Requiere
  `EnableSharing` en el servidor; Jellyfin oculta la sección.
- **Robustez:** `getUser` no existe en Navidrome (404) → se usa el usuario
  configurado; IDs de carpeta numéricos o textuales se aceptan por igual.

## v1.1.4 — 2026-11-26

- **Letras en caché persistente:** nueva tabla Room `lyrics_cache` (TTL de
  7 días, máx. 500 canciones) junto a la caché en memoria. La primera lectura
  viene de memoria/disco; solo se consulta el servidor si no hay copia.
- **Precarga:** al empezar a sonar una pista se descargan sus letras en
  segundo plano (debounce de 400 ms para saltos rápidos), de modo que abrir
  el panel de letras no espera a la red.
- **Reproductor ampliado:** botón ⋯ alineado a la derecha de las estrellas
  de rating (abre el mismo menú del long-press) y swipe hacia arriba para
  mostrar la cola.

## v1.1.3 — 2026-11-26

Fix de letras que nunca cargaban:

- **Causa:** el cliente llamaba al endpoint clásico `getLyrics` con
  parámetro `songId`, que Navidrome ignora (ese endpoint solo entiende
  `artist`+`title`) y responde `lyrics.value` vacío → "Lyrics not found"
  → loader infinito. El endpoint OpenSubsonic correcto es
  `getLyricsBySongId?id=` (extensión `songLyrics`), que devuelve
  `lyricsList.structuredLyrics`.
- **Fix:** `getLyricsBySongId?id=` cuando el servidor anuncia `songLyrics`;
  fallback clásico `getLyrics?artist=&title=` (con metadatos de la pista)
  para servidores sin la extensión; se parsean ambas formas (`lyricsList`
  y `lyrics.value`).

## v1.1.2 — 2026-11-26

Hotfix de crash:

- **Crash "Key was already used" en Populares del artista**: Navidrome
  puede repetir una canción en `getTopSongs`; las claves duplicadas del
  `LazyColumn` cerraban la app al tocar una fila. `getArtistTopSongs`
  ahora deduplica por id y la clave incluye el índice.

## v1.1.1 — 2026-11-26

Hotfix de crash:

- **Crash "Player is accessed on the wrong thread"**: el loop de progreso
  leía `player.currentMediaItemIndex` dentro de un `Dispatchers.IO`
  (guardado de posición/bookmark P1-16). Media3 cierra la app si el player
  se toca fuera del hilo main — pasaba a los pocos minutos de reproducir
  y a veces al abrir con restauración de cola. El índice ahora se captura
  en main antes de saltar a IO.

## v1.1.0 — 2026-11-26

Lote de sincronización servidor + radio + listas del servidor:

- **P0-73** · Favoritos con fuente de verdad en el servidor (restore tras reinstalar).
- **P0-74** · Auth Navidrome por API key cuando el servidor la expone.
- **P0-75** · Compatibilidad Jellyfin 12 (endpoints y DTOs nuevos).
- **P0-76** · Playback Jellyfin (resume, transcodificación, letras).
- **P1-16** · Continuidad de reproducción (cola del servidor, `saveQueue`/`restoreQueue`).
- **P1-17** · Radio y autoplay (`getSimilarSongs2`/`InstantMix` + fallback local, `radio_autoplay`).
- **P1-18** · Listas del servidor (`getAlbumsSorted`, `getTopSongsOfArtist`, `getSongsByGenre`; "Populares" en artista).
- **P1-19** · Capacidades OpenSubsonic (`getOpenSubsonicExtensions` al autenticar, `formPost` para playlists grandes, `transcodeOffset` en seeks, `getTopSongs?id=`).
- **QA Biblioteca** · Descargas reubicadas a la landing + descarga por pista; toggle grid/lista real en Pistas; refresh con timeout de 30 s y auto-descarte del mensaje (sin loader pegado).

## v1.0.9 — 2026-11-26

### P0-72 · Notificación: fondo con color de acento
- El mini reproductor de notificación ahora usa un fondo con gradiente
  atenuado derivado del color de acento de la carátula (en vez del fondo
  blanco/gris estático), manteniendo esquinas redondeadas y contraste de
  texto/iconos en Android 10+.

## v1.0.8 — 2026-11-26

### V1.1-4 · Licencias + firma de release + changelog
- Nueva pantalla **"Licencias"** en Settings con las dependencias
  open-source del proyecto y su licencia (AboutLibraries).
- **Firma de release**: keystore propio (`keystore/` + `keystore.properties`,
  ambos locales/gitignored) con `assembleRelease` (R8 + shrink) firmado.
  El APK de release usa `com.sofi.music`; los builds de desarrollo usan
  `com.sofi.music.debug`.
- Este `CHANGELOG.md` y `RELEASE_CHECKLIST.md`.

### P0-70 · Chevron de minimizar flotante
- El chevron del reproductor ya no ocupa una fila superior: flota en
  posición absoluta sobre la esquina de la carátula (~60 dp ganados).

### P0-71 · Notificación rota en Android 10-12
- Tarjeta gigante con fondo blanco fijo y sin playhead → altura fija de
  92 dp (imposible de estirar), playhead con dos barras tematizadas
  (tinta oscura en tarjeta clara / clara en tarjeta oscura) y fondo
  redondeado intercambiable (`setBackgroundResource`).
- Limpieza: llamadas duplicadas al builder y 3 drawables muertos
  eliminados.

## v1.0.7 — 2026-11-26

Inicio de la estabilización v1.1:

- **V1.1-1** · Biografía de artista (Navidrome `getArtistInfo2` /
  Jellyfin `Overview`, cacheada en Room).
- **V1.1-2** · Compartir playlist como texto (nombre + canciones
  numeradas).
- **V1.1-3** · Toggle de animaciones en Settings → Accesibilidad.
- **P0-63** · Mini reproductor: controles sin duplicados, timeline
  continuo, bloqueo sin recortes y look Symfonium (portada difuminada +
  tema dinámico por luminancia).
- **P0-64** · Artista: banner sin avatar circular.
- **P0-65** · Menú contextual completo en el álbum (ver, reproducir,
  aleatorio, cola, playlist, descargar, favorito, ir al artista).
- **P0-66** · Pantalla encendida mientras las letras son visibles.
- **P0-67** · Carrusel "Álbumes sugeridos" (mismo género, otros artistas).
- **P0-68** · Overview del artista con 3 líneas + "Ver más".
- **P0-69** · Listas del Home: 3 por defecto, +3 por toque, máx. 9.

## v1.0.6 — 2026-11-26

- **P0-60** · El aviso persiste al cerrar la app con música en play
  (foreground explícito + `START_STICKY`); pausa = cierre total.
- **P0-61** · Aviso rediseñado (fondo negro + tira de acento).
- **P0-62** · Arreglado el picker de crear playlist (abría el diálogo
  directamente y cerraba el flujo).

## v1.0.5 — 2026-11-26

- **P0-59** · Búsqueda rediseñada: recientes persistidas, orden
  Artistas → Álbumes → Playlists → Pistas, secciones expandibles con
  "Ver más (N)" y navegación completa.

## v1.0.4 — 2026-11-26

- **P0-56** · Página de artista completa (banner, acciones, favorito,
  biografía, cuadrícula con menú contextual).
- **P0-57** · Carrusel "Artistas similares" con datos del servidor.
- **P0-58** · Sección "Mejor valoradas" en el Home.

## v1.0.3 — 2026-11-26

- **P0-53** · Indicador de descargas (icono Material + spinner).
- **P0-54** · Estrellas de rating en dorado fijo `#FFC93C`.
- **P0-55** · Letras un poco más grandes.

## v1.0.2 — 2026-11-26

- **P0-52** · Descarga de playlists: etiquetas unificadas, el botón
  abre el sheet de descarga que funciona y los reintentos de WorkManager
  ahora sí se ejecutan (`REPLACE` en vez de `KEEP`).

## v1.0.1 — 2026-11-26

- **P0-51** · El servicio publica y actualiza la notificación del mini
  reproductor (título, artista, carátula, controles, Detener, bloqueo y
  acento). Antes solo aparecía el placeholder "Playback".
- Los assets de release pasan a llamarse `sofi-fy-<versión>.apk`.

## v1.0.0 — 2026-11-25

**Primera versión estable.** Cliente con Material 3, tema dinámico desde
la portada y reproductor completo:

- Reproductor ampliado limpio (rating bajo la portada, metadatos
  navegables, arrastrar para minimizar, swipe = anterior/siguiente).
- Home con secciones configurables y 6 estilos de card.
- Biblioteca: cuadrícula minimalista, álbumes multi-disco, detalle de
  playlist con mosaico.
- Notificación MediaStyle con carátula y controles.
- Correcciones: descarga de playlists, sheet de descarga sin desbordes,
  marquesina en títulos largos, multi-servidor y caché de portadas.

## Fases anteriores

- **v0.9.0-beta.1 → beta.40** (2026-11-23 → 2026-11-25, pre-release):
  40 betas de desarrollo continuo (beta.10 se omitió).
