# Changelog — sofi-fy (Subsonic / Navidrome / Jellyfin / local).
Formato resumido por release; el detalle de cada tarea vive en el backlog
del proyecto (Obsidian `17_REFACTOR_BACKLOG`).

## v1.2.47 — 2026-12-25

- **Jam LAN UX**: se mantiene visible el mini reproductor en `Routes.JAM` y se amplía el margen inferior de la lista (`bottomPadding + 48 dp`) para que el final de la pantalla Jam no quede tapado por el mini reproductor (unirse, permisos, añadir/buscar, cola).
- **Descubrimiento automático de Jams**: la pantalla Jam inicia NSD/mDNS (`_sofi-jam._tcp`) al entrar en estado inactivo y muestra un panel «Unirse a una Jam» con spinner, anfitriones descubiertos filtrados por fingerprint del servidor y estados vacíos; tocar un anfitrión abre un diálogo que solo pide el PIN de 6 dígitos. La IP:puerto manual queda como opción avanzada desplegable y la búsqueda se detiene al salir de la pantalla.
- **Agregar a Jam desde cualquier menú de canción**: nueva acción condicional «Agregar a Jam» en los menús de pulsación larga/⋯ de Home, Ver más, Biblioteca, Álbum, Artista, Género, Playlist y NowPlaying cuando el dispositivo es invitado conectado y el anfitrión permite añadir pistas; el puente `core-ui`/`JamGuestActions` valida sesión, permiso, proveedor Navidrome y pista antes de enviar `AddTrack`, y muestra feedback (Toast) del resultado del anfitrión fuera de la pantalla Jam.
- Mantiene el resto de novedades de v1.2.46: LAN Jam MVP (Navidrome + misma LAN, Fase 1 host-driven y Fase 2 experimental), snapshots de cola acotados a 100 pistas / frame 128 KB, corrección del `StackOverflowError` de callbacks Java-WebSocket y debug instalado en el Huawei.

## v1.2.46 — 2026-12-25

- **LAN Jam (MVP, Navidrome + misma LAN)**: nueva feature `feature-jam` para escucha compartida estilo Spotify Jam. El anfitrión crea una sesión con su servidor Navidrome y comparte IP:puerto + PIN de 6 dígitos; los invitados descubren por NSD/mDNS (`_sofi-jam._tcp`, filtrado por fingerprint canónico del servidor) o entran manualmente con `IP:puerto`, esperan aprobación explícita del host y reciben su propia identidad/token efímero.
- **Fase 1 host-driven**: solo el anfitrión reproduce audio. Invitados ven cola/ahora suena, añaden pistas desde su propia biblioteca Navidrome (búsqueda filtrada por instancia), votan para saltar con umbral configurable y pueden ser expulsados; el host siempre puede saltar, expulsar, terminar y ajustar permisos. Sin transferencia de audio, credenciales, URLs de stream ni carátulas autenticadas; el host valida cada `remoteSongId` contra su propio cliente y asigna `addedBy`.
- **Fase 2 experimental**: opción «Escuchar también en este dispositivo» para que el invitado reproduzca la misma pista con su propia conexión, con sincronización best-effort por posición.
- **Ciclo de vida**: sesión propiedad de `MusicPlaybackService` mediante puerto `JamRuntime` en `core-media`; termina al parar el servicio, cerrar la app/servicio, perder red o cerrar sesión; WifiLock/multicast lock solo mientras hay Jam activa. La cola resultante del host permanece en la persistencia normal.
- **UI**: nueva pantalla `Routes.JAM` (iniciar/anfitrión/invitado/cola/permisos/escucha experimental) accesible desde NowPlaying (menú) y Settings solo cuando hay al menos un proveedor Navidrome; con solo Jellyfin/local no aparece nada de Jam. El mini reproductor flotante se oculta en la pantalla Jam para no tapar los controles inferiores (unirse, permisos, añadir/buscar).
- **Transporte**: WebSocket JSON versionado sobre `Java-WebSocket 1.5.7` (servidor + cliente ligeros); frame máximo 128 KB y snapshots de cola acotados a una ventana de 100 pistas alrededor de la actual para soportar colas restauradas enormes sin superar el frame ni congelar la UI. El PoC de transporte (`jam-poc`, eliminado antes del commit) compiló para ambos candidatos (Ktor Server CIO/WebSockets 3.0.2 y Java-WebSocket 1.5.7); se eligió Java-WebSocket por huella mínima y suficiencia LAN. Transporte real verificado en el Huawei (host de la app + cliente WebSocket local en la LAN: join, aprobación, añadir/votar, salir) con frame de snapshot de 21.5 KB < 128 KB.
- **Permisos**: `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` para NSD/multicast y WifiLock de Jam.
- `MusicProvider.getSong` para resolución puntual de canciones por id compuesto (implementado en Navidrome; default no soportado).
- **QA pendiente**: validación física colaborativa con dos dispositivos y mismo Navidrome en LAN queda pendiente de feedback de testers tras publicar la release.

## v1.2.45 — 2026-12-24

- UI responsive/landscape (T0–T7): nuevo sistema de layout adaptativo (`AdaptiveLayout` con tokens `LocalAdaptiveLayout`, `LocalAdaptiveGutter`, `LocalContentMaxWidth`, `columnsFor`, `isCompactHeight`), Navigation Rail en landscape, two-pane en NowPlaying/PlaylistDetail/AlbumDetail, diálogos (ActionSheet, SmartPlaylistEditor) acotados a pantalla en landscape, grids adaptativas, My Library compactado (cards de categoría con `heightIn(max = 112.dp)`, header inline con chip), y gutters adaptativos en Settings/Auth/Downloads/Search.
- NowPlaying: en landscape las letras van a la izquierda (60%) y el timeline de onda + controles a la derecha (40%); `contentPadding` del LyricsList ajustado (24 dp) para no empujar las letras hacia abajo.
- Blur: restaurado el patrón documentado en `22_GLASS_BLUR_SOFI_BOOK` (`hazeSource` en el modifier del `NavHost`; mini player/bottom bar como hermanos del NavHost).
- Smart playlists: el editor se reescribió limpio (AlertDialog portrait intacto; en landscape diálogo acotado a pantalla con body en scroll y botones visibles) y la regla **Favoritos (Sí/No)** en reglas.
- Playlists: prevención de duplicados al añadir canciones (silencioso, por identidad visual), dedup en `rewriteSongs` y nueva acción «Eliminar duplicados».
- Favoritos: el toggle en NowPlaying (pantalla completa), mini player y portada del reproductor ahora observa Room (`observeSong`) y refleja el estado real.

## v1.2.44 — 2026-12-23

- Fix shuffle: al activar shuffle (o cargar una cola con shuffle activo) la pista actual queda fija en primer lugar y el resto se mezcla; evita que la reproducción termine en la última/penúltima dejando canciones sin sonar con repeat off.
- Home: recomendaciones nativas locales (favoritos, reproducciones, rating, recencia, género/artista/álbum), sin endpoints nuevos. La tarjeta destacada muestra recomendaciones y rota cada 4 s cuando hay historial; usuario nuevo mantiene el álbum aleatorio.
- Home: nuevas secciones «Recomendado para ti» y «Smart playlists» (se ocultan si no hay datos). Dos estilos nuevos con carátula: destacada bold/showy para recomendaciones y minimal compacta para smart playlists.
- Smart playlists: sugerencias de género/artista al editar reglas (autocompletado desde la biblioteca local).
- Smart playlists: la pestaña SMART pasa a grid de 2 columnas con carátula (mosaico 2×2 de hasta 4 portadas, o placeholder), botón play y subtítulo «N canciones · smart»; acciones en hoja ⋯ / long-press (Reproducir, Aleatorio, Editar reglas, Eliminar).

## v1.2.42 — 2026-12-23

- P3/v2: moods/BPM ya ponderan la radio de Navidrome cuando la pista semilla tiene análisis; servidores sin metadatos siguen con el aleatorio habitual.
- P3/v2: ficha técnica ampliada con IDs MusicBrainz por tipo (pista, álbum, artista, release group), BPM, moods y «Tipo: Audiolibro». Jellyfin mapea `ProviderIds` completos e incluye `AudioBook` en listados, búsqueda, favoritos, género, artista y carpetas; Navidrome detecta audiolibros por heurística.
- P3/v2: `reportPlayback` (`playbackReport`) conectado al hook de reproducción en Navidrome con guarda de extensión y no-op silencioso si el servidor no lo anuncia.
- P3/v2: `getSonicSimilarTracks`/`findSonicPath` (`sonicSimilarity`) con guarda de capacidades y fallback a `getSimilarSongs2` → radio ponderada; `MusicProvider` aporta defaults vacíos para proveedores sin la extensión.
- M8: UI completa de smart playlists en la pestaña SMART (crear/editar con nombre, descripción, combinador AND/OR, campos, operadores y validación; reproducir y eliminar con confirmación), reutilizando el motor y el almacenamiento local existentes.

## v1.2.41 — 2026-12-23

- Fix reproducción en segundo plano (Android 13, pantalla apagada): la notificación de reproducción ya no se reconstruye cada segundo con bitmaps grandes mientras la pantalla está apagada. Los cambios de pista/estado siguen actualizando al instante y el progreso solo se refresca con la pantalla encendida.
- Notificación: fondos de tarjeta y carátulas difuminadas se cachean por acento/portada en vez de asignarse en cada tick; los cambios de estado reafirman el foreground y los ticks de progreso solo actualizan la notificación (sin re-promover el servicio).
- Widget: deja de repintarse cada 5 s con la pantalla apagada (solo se refresca con pantalla encendida o cambios reales de reproducción).
- Defensivo: errores al construir/actualizar la notificación se registran en logcat sin tumbar la reproducción.

## v1.2.40 — 2026-12-23

- Sync de playlists: una operación sobre una playlist que ya no existe en el servidor («not found») deja de reintentarse para siempre y de bloquear la cola FIFO; se descarta la entrada y la playlist queda marcada `SYNC_FAILED`.
- Playlists: al refrescar, si el servidor deja de listar una playlist ya sincronizada, la app conserva el espejo local (antes lo borraba en cascada con sus canciones) y lo marca `SYNC_FAILED` para poder recuperarlo.
- Playlists: nueva acción «Volver a subir al servidor» en el menú de una playlist `SYNC_FAILED`: limpia el `remoteId`, encola CREATE + REPLACE_SONGS y cancela la cadena de WorkManager en backoff para ejecutarlo ya.
- Playlists: el indicador de cambios pendientes muestra siempre «Retry»: re-arma toda la cola (PENDING y FAILED) y cancela el backoff para sincronizar al instante.

## v1.2.39 — 2026-12-23

- Reproductor ampliado: el carrusel previsualiza el vecino real de reproducción (con shuffle y repeat incluidos) usando `peekNextTrack`/`peekPreviousTrack` del player. Antes se derivaba de `queue[index ± 1]`, así que las cards no coincidían al arrancar desde una playlist o al activar shuffle.

## v1.2.38 — 2026-12-23

- Fix crash en la búsqueda al escribir (>3 caracteres): claves duplicadas en el LazyColumn de resultados. Se deduplican canciones/álbumes/artistas/playlists por id en el merge y se prefijan las claves por sección.
- Playlists: la página pasa a grid de 2 columnas con card (portada, nombre, nº de canciones) y botón play en la esquina; se eliminó el icono de refresco de la barra superior.
- Fix: el botón play de las cards de playlist (Home y Playlists) no reproducía si la fila solo traía metadatos; ahora carga las canciones bajo demanda.
- My Library/Pistas rediseñada: sin iconos muertos en la cabecera de las subrutas, controles de reproducir/aleatorio y lista estilo Home (portada, título/artista, duración, badge y menú) con equalizer en la pista activa; favorito desde el menú de acciones.
- Pistas: índice alfabético A-Z (más «#») en el borde derecho con toque/arrastre; normaliza tildes y símbolos iniciales y ordena la lista con la misma clave.

## v1.2.37 — 2026-12-22

- Jellyfin: la sync pagina de verdad (`StartIndex` + `TotalRecordCount`) álbumes, canciones, artistas y contenido de carpetas; ya no se trunca a 500/1000 items. Se elimina el N+1 de detalle por álbum (2 peticiones por álbum), que dominaba el tiempo de importación.
- Jellyfin: «Escanear ahora» usa el endpoint real `POST /ScheduledTasks/Running/{id}` (antes 404), y `/Users/{id}/Views` se parsea con su wrapper `Items` de Jellyfin 12 (antes fallaba «No se pudo leer folders»).
- Jellyfin: el streaming en calidad Original usa `/Audio/{id}/stream?Static=true`; el endpoint legacy `universal` devolvía 401 en Jellyfin 12.1 aunque el token fuera válido.
- Jellyfin: artistas similares en el detalle de artista (`GET /Artists/{id}/Similar`).
- Jellyfin: se detecta `Policy.IsAdministrator` en `/Users/Me`; las acciones de administración (escaneo) se ocultan a cuentas no-admin y no se llama al endpoint gated.
- Eliminar un servidor ahora purga todas sus referencias: descargas (filas, archivos, artworks y trabajos en cola), playlists espejo con su cola de sync, artistas seguidos y letras cacheadas, además de la biblioteca. La purga va en lote, el servidor desaparece de la lista al instante, se muestra un snackbar de progreso y la cola/mini reproductor dejan de mostrar sus pistas.
- «Sincronizar» en Administración ya no lanza un escaneo del servidor: solo refresca la biblioteca y las letras (el escaneo es «Escanear ahora»).

## v1.2.36 — 2026-12-22

- Lyrics: al arrastrar hacia abajo se desliza **todo el panel** siguiendo el dedo (antes solo se movía la píldora) y se cierra al soltar pasado el umbral; por debajo del umbral vuelve a su sitio.

## v1.2.35 — 2026-12-22

- Reproductor ampliado: carrusel de portadas con arrastre (la vecina entra desde el borde y la actual se empuja; al soltar más allá del umbral ~80 dp cambia la pista, si no vuelve con spring). Precarga solo las portadas vecinas (±1) usando la clave estable de Coil.
- Al cambiar de canción (siguiente/anterior, botones o swipe) la reproducción arranca aunque estuviera en pausa.
- Lyrics: mini controles inferiores (miniatura + anterior/play-pausa/siguiente) y zona de arrastre de 44 dp para cerrar el panel tocando o deslizando hacia abajo.
- Smart cache: prefetch discreto al entrar a Home (máx. 3 pistas recientes), solo en Wi-Fi, con caché activa y sin modo offline (P2-3).
- Carátula de fallback solo cuando la URL es nula: ya no se muestra como placeholder de carga (parpadeo en cada portada).

## v1.2.34 — 2026-12-22

- Refactor de calidad y Clean Architecture: IDs compuestos centralizados en `ProviderIds` (core-model), formateo de tiempo/bytes/HTML compartido en `core-common/Formatting.kt`, merge visual puro extraído a `LibraryMerge.kt` y Quick Connect de Jellyfin orquestado por `ProviderManager.QuickConnectSession`.
- `feature-auth` desacoplado de `core-network`, `core-ui`, `provider-api` y `provider-jellyfin` (sin dependencias Ktor/Jellyfin directas).
- Pantallas grandes divididas en archivos por responsabilidad: Home (`HomeSections`/`HomeCards`/`HomeRows`), NowPlaying (`NowPlayingComponents`), Library (`LibraryCategories`/`LibraryLists`, `AlbumDetailComponents`, `ArtistDetailComponents`), Playlists (`PlaylistComponents`/`PlaylistDetailScreen`) y Settings (`SettingsComponents`/`SettingsColorPickers`).
- Limpieza de comentarios obsoletos y etiquetas internas de planificación en código y recursos; logs de depuración eliminados.

## v1.2.33 — 2026-12-22

- Fix Navidrome: `scrobble` volvía a llamar al endpoint inexistente `player`; restaurado `scrobble?id={songId}&submission=true`.
- Limpieza de código muerto tras auditoría completa: eliminada la cadena `getGenres` de `MusicProvider`/Navidrome/Jellyfin/Local y DTOs `SubsonicGenre`/`SubsonicGenres` (los géneros salen de Room); retirados `QueryParams`, `safeApiCall`, `ContextMenu` (`GlassDropdownMenu`/`ContextMenuItem`), `ShareButton`, `SongGrid`, `forceRepaint`, `WidgetConfiguration` residual y constantes/métodos sin call sites en ViewModels, repositorios, DAOs, `SettingsStore`, `CredentialStore`, `AudioMetadata` y `BaseTheme`.
- Dependencias muertas retiradas de `gradle/libs.versions.toml`: Glance, JUnit 5, MockK, Turbine, `media3-ui` y `compose-ui-test-junit4` (el widget es `AppWidgetProvider`/`RemoteViews` nativo).
- Documentación sincronizada con el código real: `05_PROVIDER_APIS` con los endpoints implementados de Navidrome/Subsonic, Jellyfin y Local; corregidas referencias obsoletas (Glance, Room v4/v6, Jellyfin 10.x legacy, widget con pantalla de configuración, ruta del repo) en README y docs del proyecto.

## v1.2.32 — 2026-12-21

- Merge visual: dos álbumes del mismo proveedor con el mismo nombre y artista (por ejemplo un álbum y su edición especial) ya no se fusionan en una sola entrada; solo se combinan copias de proveedores distintos.
- Playlists: cada cuenta ve solo sus propias listas del servidor. En Subsonic/Navidrome se filtran las listas públicas o compartidas de otros usuarios usando el `owner` del DTO; las que ya se hubieran importado se eliminan en la siguiente sincronización. Jellyfin no expone el propietario en su API (solo `CanDelete`/`Shares`), así que allí queda pendiente.

## v1.2.31 — 2026-12-21

- Carátula de fallback para canciones sin imagen (`fallback_music_thumbnail`), aplicada en toda la app a través de `CoverImage`.
- Jellyfin: el artista de una pista ya no cae al nombre del álbum (`Artist` → `ArtistItems` → `AlbumArtist`); si artista y álbum coinciden, el reproductor muestra la línea una sola vez.
- Cristal de las superficies flotantes (mini reproductor y barra inferior): relleno uniforme para seguir siendo legible cuando el blur de Haze no está disponible, y sombra en los textos del mini reproductor.
- **Pendiente conocido**: en Android 10 el blur de fondo (fallback RenderScript de Haze) no se dibuja en algunas pantallas, p. ej. Settings, aunque sí en Home. El cristal se mantiene legible por su relleno; la causa raíz queda en investigación.

## v1.2.30 — 2026-12-21

- Blur real en Android 10/11: Haze 1.6.10 activa el fallback RenderScript en el mini reproductor y la barra inferior (antes, por debajo de API 31, solo se pintaba un scrim). Compose BOM 2025.05.00, material3 1.3.2 y activity-compose 1.10.1.
- Lyrics rediseñadas: portada de fondo difuminada (blur a nivel de bitmap, funciona en API 29), degradado con el color de acento, riel por línea, línea activa destacada y timeline con waveform interactivo (tap o arrastre para saltar) con tiempos actual/total.
- Waveform compacto también en el reproductor ampliado, en lugar de la barra fina de progreso.
- Reproductor ampliado rediseñado: fondo con la portada difuminada, carátula flexible, espaciados consistentes, botón de play con halo y acciones rápidas abajo (Letra, Cola, Compartir, Más). Corregido el padding de insets duplicado que dejaba un hueco vacío inferior.
- Borde neón animado alrededor de la portada (cometa de luz que recorre el perímetro) y glow neón en el waveform.
- Separación entre mini reproductor y menú inferior reducida de 16 dp a 6 dp.
- Menú de long-press con acabado de cristal tintado por el acento.

## v1.2.29 — 2026-12-18

- Letras en línea: el switch explica que se consulta LRCLIB bajo demanda (al abrir la letra), no descarga la biblioteca.
- Nueva acción «Probar con la canción actual» en Settings → Servidor → Carpetas locales: informa si hay letras y su origen, o el motivo de no encontrarlas.
- La pantalla de letras vacía ahora indica que se buscó en biblioteca, servidores y (si está activo) LRCLIB.

## v1.2.28 — 2026-12-18

- Merge visual multi-servidor: una sola fila por canción, álbum y artista aunque exista en varios proveedores (las copias se conservan en Room con `mergeKey`, Room v8).
- Favoritos y ratings de un elemento fusionado se replican a todas sus copias.
- Playlists: al agregar una canción fusionada se usa la copia del servidor de la playlist; crear una playlist desde una canción la crea en el servidor de esa canción; al crear desde Playlists se elige servidor (o «Solo local») y el detalle muestra a cuál está ligada.
- Fix: «Crear playlist nueva» desde el menú contextual abre el diálogo de nombre al primer intento (antes el cierre del sheet borraba el objetivo).
- Optimización: el merge se ejecuta fuera del hilo principal y el refresco de playlists resuelve canciones en un solo query.

## v1.2.27 — 2026-12-18

- Jellyfin 12: se usa el header `Authorization: MediaBrowser …` (el legacy `X-Emby-Authorization` ya no se acepta y devolvía 400 en el login).
- Quick Connect reparado: usa la URL del servidor, la ruta `/QuickConnect/Initiate` y el modelo real (`Code`/`Authenticated`); al aprobar, la sesión se registra con su token.
- Reproducción local: si la cola restaurada apunta a una canción que ya no está en Room, el stream se resuelve igual desde el id (la URI del archivo va embebida).
- Home: nueva sección «Música local», visible solo cuando hay canciones del dispositivo.
- Biblioteca local: `cover.jpg`/`folder.jpg` de la carpeta como carátula cuando el archivo no trae arte embebida.
- Letras locales: archivos `.lrc` junto a la canción (con timestamps sincronizados).
- «Mejorar biblioteca local»: rescan manual desde Settings → Servidor; completa artista/álbum desde el nombre del archivo y la carpeta cuando faltan tags.
- «Letras en línea» (opcional, apagado por defecto): busca en LRCLIB cuando no hay letras locales ni del servidor.

## v1.2.26 — 2026-12-18

- Multi-servidor: «Agregar servidor» ya no cierra el formulario; cada canción se resuelve contra el servidor que realmente la contiene y la sincronización continúa aunque un servidor falle.
- Biblioteca local por carpeta: el botón abre el selector nativo de directorios (SAF), la carpeta se escanea recursivamente (título, artista, álbum, duración, carátula embebida) y se reproduce con su URI persistido.
- Settings: nueva pantalla «Servidor» que agrupa cuentas conectadas, cerrar sesión, carpetas locales, administración del servidor, enlaces públicos y continuidad.
- Cerrar sesión de un servidor deja de sincronizarlo y retira su música de la biblioteca local (los datos del servidor no se tocan).
- Playlists: al sincronizar con el servidor solo viajan las canciones de ese servidor; las locales o de otro proveedor se mantienen en el espejo local para que la lista no cambie para el usuario.

## v1.2.25 — 2026-12-14

- Settings rediseñado con navegación por grupos (Conexión, Inicio, Apariencia, Reproducción, Descargas, Accesibilidad, Servidores, Administración, Continuidad, Acerca de) y filas consistentes.
- Editor de «Página de inicio» rediseñado: ojo para mostrar/ocultar cada sección (en vez de switch), chips etiquetados de Estilo y Tamaño y reordenación arrastrando el asa (con acciones accesibles «Mover arriba/abajo»). El acceso se movió al inicio de Settings.
- Chips con estado de selección expuesto a lectores de pantalla (`Role.RadioButton`).
- Contraste corregido: switches con thumb blanco sobre el track de acento, estado apagado visible, chips con texto primario y textos secundarios más legibles.
- Personalización de color más intuitiva: cuadrícula de temas con nombre y check de selección; en "Custom", vista previa en vivo, selector visual de color (área de saturación/brillo + franja de tono) y sliders de ajuste fino.
- Enlaces públicos: el enlace recién creado se copia al portapapeles; cada enlace se puede seleccionar, copiar, compartir o revocar.
- La versión de la app (`versionName` + `versionCode`) aparece en el footer de Settings.

## v1.2.24 — 2026-12-14

- Barra inferior: cada elemento (Home, Library, Search, Favorites, Playlists, Settings) vuelve siempre a la pantalla principal de su sección, sin importar en qué detalle estés. Se dejaron de guardar/restaurar pilas de navegación que hacían que el botón pareciera no responder.

## v1.2.23 — 2026-12-14

- Menú inferior visible también en detalles de álbum y artista.
- Indicadores de descarga por canción y estado activo en la cabecera de álbum.
- Las playlists descargadas quedan registradas y descargan canciones que se agreguen después, también tras sincronizar cambios remotos.
- Descargar de nuevo una canción, álbum o playlist permite quitar sus archivos guardados.
- Acciones de playlist y descarga reordenadas en el menú contextual del reproductor.
- Compartir genera una tarjeta con carátula, título y artista, y abre el selector del sistema con permisos de lectura de URI.
- Widget reimplementado con RemoteViews nativo (un solo flujo de renderizado y controles); diseño compacto con padding reducido, progreso y sin pantalla de configuración (todo por defecto).
- Corregido crash al abrir la app o el reproductor después de cargar carátula en el widget (bitmap de Coil reciclado).
- Room v7 registra playlists descargadas y migra las que ya tenían todas sus canciones guardadas.

## v1.2.22 — 2026-11-29

- **Widget 100% AppWidgetManager.** Cambiado de Glance a `AppWidgetManager.updateAppWidget()` directo. Bypass completo del caching de Glance en Huawei.
- **Click en carátula** abre reproductor ampliado.
- **Botón Favorito:** corazón rojo (#E63328 = FavoriteRed) al marcar, outline blanco al desmarcar.
- **Botón Anterior** (prev) funcional.
- **Border radius 16dp** en fondo widget.
- **layout.xml propio** con arte, artista, prev/play/pause/next/fav.
- `forceRepaint()` y `PlayPauseAction` usan solo `directUpdate()` / `WidgetRefresher.forceRepaint()`, sin llamadas a `Glance.update()`.

## v1.2.21 — 2026-11-30

- **Fase F · Widget: fixes de actualización.** Mejoras针对 los 4 síntomas históricos:
  - **Play/pause responde al instante:** `PlayPaintAction` fuerza `update(id)+updateAll` directo sin pasar por el coalescer de `WidgetRefresher`.
  - **Siguiente/anterior inmediatos:** `NextAction`/`PreviousAction` usan `WidgetRefresher.forceRepaint()` para repintar sin espera.
  - **Carátula sin pegamento:** `ArtworkCache.artworkOrLoad()` carga síncrona la primera vez (placeholder + carga async + repintado posterior).
  - **Progreso más fluido:** muestreo de posición reducido de 10 s a 5 s.

