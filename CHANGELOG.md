# Changelog — sofi-fy (Subsonic / Navidrome / Jellyfin / local).
Formato resumido por release; el detalle de cada tarea vive en el backlog
del proyecto (Obsidian `17_REFACTOR_BACKLOG`).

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

