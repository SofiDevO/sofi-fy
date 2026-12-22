# Fase A: Offline Mode Refinements - Status

## Overview
Implementation of Fase A: separate permanent (💾) from smart cache (⚡) downloads in the Downloads screen, with filtering UI and updated badge logic.

## Status: ✅ COMPLETE

## Build Verification
```
./gradlew assembleDebug --no-configuration-cache
BUILD SUCCESSFUL in 9s
```

## Requirements Met

### 1. Separate smart-cache from permanent offline downloads
- DownloadScreen shows two distinct sections filtered by chips (Todo/Descargas/Caché)
- `downloadStatuses` and `downloadedAlbumIds` in DownloadRepository filter to `PERMANENT + COMPLETED`

### 2. Icons
- 💾 (Bolt) icon for permanent downloads in DownloadRow
- Bolt icon for cache downloads in DownloadRow
- Filter chips without icon tint (theme compatibility)

### 3. Badge Logic
- Only `PERMANENT + COMPLETED` items show as "downloaded" in Biblioteca/Home/Playlists
- `downloadedAlbumIds`: filters to `kind == PERMANENT && status == COMPLETED`
- `downloadStatuses`: filters to `kind == PERMANENT && status == COMPLETED`

### 4. Filter UI
- Three chips: Todo (ALL), Descargas (PERMANENT), Caché (CACHE)
- onClick handlers switch the filter
- Empty state messages per filter section
- Chips without icon tint for theme compatibility

## Key Files Modified

| File | Changes |
|------|---------|
| `core/core-providers/.../DownloadRepository.kt` | `downloadedAlbumIds` and `downloadStatuses` filter to `PERMANENT + COMPLETED` |
| `feature/feature-downloads/.../DownloadsViewModel.kt` | ViewModel with download state flows |
| `feature/feature-downloads/.../DownloadsScreen.kt` | Filter chips, DownloadRow with kind-based icons, empty states |

## acceptance: 3 permanentes + 2 cacheadas muestra 2 secciones diferenciadas ✅

## Next: Fase B - Carátulas offline

> [!note] Estado 2026-12-22 (v1.2.33)
> Fase A quedó publicada en v1.2.17. Las fases B–E se completaron y publicaron en v1.2.17–v1.2.20; este documento se conserva como registro histórico de Fase A. El estado vigente está en `CHANGELOG.md` y en Obsidian `AI_CONTEXT.md`.