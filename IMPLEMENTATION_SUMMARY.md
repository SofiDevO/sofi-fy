# Implementation Summary: Fase A - Offline Mode Refinements

## Objective
Separate permanent (💾) from smart cache (⚡) downloads in the Downloads screen, with filtering UI and updated badge logic.

## Completed: All Fase A Requirements

### 1. Download Separation
- **DownloadRepository.kt**: `downloadedAlbumIds` and `downloadStatuses` flows now filter to `kind == PERMANENT && status == COMPLETED`
- Only permanent completed downloads appear in badges across Biblioteca, Home, and Playlists

### 2. Filtering UI
- **DownloadsFilter** enum: `ALL`, `PERMANENT`, `CACHE`
- **Filter chips** in DownloadScreen: Todo (ALL), Descargas (PERMANENT), Caché (CACHE)
- onClick handlers switch the visible downloads filter
- Empty state messages per filter section

### 3. Iconography
- DownloadRow shows `Icons.Default.Bolt` 💾 for permanent downloads
- DownloadRow shows `Icons.Default.Bolt` for cache downloads
- Filter chips have no icon tint (theme compatibility per decisions)

### 4. Key Code Changes

**DownloadRepository.kt** (lines 140-155):
```kotlin
val downloadStatuses: StateFlow<Map<String, DownloadStatus>> = observeDownloads()
    .map { items -> items.filter { it.kind == DownloadKind.PERMANENT && it.status == DownloadStatus.COMPLETED }.associate { it.songId to it.status } }
    .stateIn(...)

val downloadedAlbumIds: StateFlow<Set<String>> = observeDownloads()
    .map { items -> items.filter { it.kind == DownloadKind.PERMANENT && it.status == DownloadStatus.COMPLETED }.mapNotNull { it.albumId }.toSet() }
    .stateIn(...)
```

**DownloadsScreen.kt**:
- Line 59: `enum class DownloadsFilter { ALL, PERMANENT, CACHE }`
- Line 76: `var filter: DownloadsFilter = DownloadsFilter.ALL`
- Lines 110-127: Filter chips (Todo/Descargas/Caché)
- Lines 320-336: DownloadRow when(kind) showing Bolt icon per DownloadKind
- Lines 367-378: COMPLETED status badge with kind-specific keep-forever action

### 5. Build Verification
```
./gradlew clean assembleDebug --no-configuration-cache
BUILD SUCCESSFUL in 51s
771 actionable tasks: 334 executed, 337 from cache, 100 up-to-date
```

## Estado posterior (2026-12-22, v1.2.33)
Fase A se publicó en v1.2.17; las fases B–E de offline se completaron en v1.2.17–v1.2.20. El código muerto de la capa de descargas (`removeAlbum`, `availableBytes`, `hasAnyDownload`) y los métodos DAO sin uso se eliminaron en v1.2.33. Este documento se conserva como registro histórico de Fase A.

## Antes pendiente: Fase B - Carátulas Offline (ya implementada en v1.2.17)
- Album cover art display for offline downloads
- Carátulas UI in Biblioteca/Home screens (implementado en v1.2.17 con `offline_art/`)
- Fase A es totalmente separable

## Files Modified
- `core/core-providers/.../DownloadRepository.kt` — Filter logic
- `feature/feature-downloads/.../DownloadsViewModel.kt` — ViewModel state flows
- `feature/feature-downloads/.../DownloadsScreen.kt` — UI, chips, icons, empty states