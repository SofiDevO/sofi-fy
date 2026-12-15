# Changelog — sofi-fy (Subsonic / Navidrome / Jellyfin / local).
Formato resumido por release; el detalle de cada tarea vive en el backlog
del proyecto (Obsidian `17_REFACTOR_BACKLOG`).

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

