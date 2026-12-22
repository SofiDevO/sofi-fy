# sofi-fy 🎵

Android music streaming client for **Navidrome** (Subsonic/OpenSubsonic), **Jellyfin** and **local files**. Jetpack Compose + Material 3, glassmorphism UI with dynamic per-album accent colors. Min SDK 29 (Android 10+).

## Setup

```bash
./scripts/setup_android_env.sh            # JDK17 + Android SDK env en esta máquina
./scripts/setup_development_no_sudo.sh    # otros equipos: JDK17 (SDKMAN), Android SDK, tools
source ~/.bashrc
./scripts/verify_setup.sh                 # environment check
./gradlew assembleDebug
```

## Project structure (v1.2.33)

```
├── app/                      # Entry point: MainActivity, MusicApp (NavHost, glass bottom
│                             # bar), MusicApplication (Hilt + Coil cover cache), AppViewModel
│                             # (LOADING/NEEDS_AUTH/READY), navigation/Destinations
│                             # (auth/add_music/home/home_layout/library/see_all/album/artist/
│                             # genre/search/now_playing/downloads/favorites/playlists/playlist/
│                             # licenses/settings)
├── core/
│   ├── core-common/          # Result sealed class, resultOf, String.toInstantOrNull
│   ├── core-model/           # Pure domain: Song/Album (+description)/Artist/Genre/
│   │                         # Playlist/Provider, SyncState, Credentials, SortOption,
│   │                         # SortOrder, ViewMode, GridSize, HomeSection, Lyrics,
│   │                         # PlayableTrack (+artistId), SmartPlaylist, Download
│   ├── core-network/         # Base Ktor client + Json (Hilt module)
│   ├── core-database/        # Room v8 (11 entidades): LibraryDao (cache-first, sort SQL,
│   │                         # DB-first search, stats, genres, followed artists),
│   │                         # DownloadDao, DownloadedPlaylistDao, PlaylistDao, LyricsDao,
│   │                         # mappers, DI. Migraciones 1→2 … 7→8
│   ├── core-datastore/       # CredentialStore (EncryptedSharedPreferences),
│   │                         # SettingsStore (base_theme, normalize_volume,
│   │                         # cache_limit_mb default 2048, download_format OPUS,
│   │                         # share_text_format, high_contrast, custom_base_color,
│   │                         # home_sections, offline_mode, …)
│   ├── core-providers/       # ★ ProviderManager (multi-provider registry, session
│   │                         # restore, removeProvider) + LibraryRepository (sync w/ stats
│   │                         # preservation, optimistic favorite/rating, merge visual
│   │                         # entre proveedores) + PlaylistRepository (optimistic + sync
│   │                         # queue) + DownloadRepository (PERMANENT/CACHE LRU, carátulas
│   │                         # offline) + LyricsRepository (memoria → Room → servidor →
│   │                         # LRCLIB) + SmartPlaylistEngine + ProviderPorts
│   ├── core-media/           # PlaybackController (single entry point, addToQueue),
│   │                         # PlayerHolder (ExoPlayer singleton, buffers 30s/120s,
│   │                         # onPlayerError retry + preload), MusicPlaybackService
│   │                         # (+ AccentMediaNotificationProvider), PlaybackPersistence,
│   │                         # StreamUrlResolver (local-first)
│   ├── core-ui/              # ArtworkColorExtractor (Palette dynamic accent +
│   │                         # DynamicAccentState.playbackAccent), CoverImage (Coil3,
│   │                         # stable cache key, sizeHint downsampling)
│   └── core-designsystem/    # BaseTheme presets, SoFiTheme (Inter typography),
│                             # AuroraBackground, GlassSurface/Chip/IconButton,
│                             # SectionHeader, ActionSheet (ModalBottomSheet menus),
│                             # RatingStars (swipe + half-star), EqualizerBars
├── feature/
│   ├── feature-auth/         # AddMusicScreen (first-run) + AuthScreen (IME-safe) +
│   │                         # AuthViewModel (multi-provider, Jellyfin Quick Connect,
│   │                         # biblioteca local SAF, session auto-restore)
│   ├── feature-home/         # Sections (featured/continue/random/recent/top/fav/
│   │                         # playlists/genres + RANDOM_ALBUMS + FAVORITE_SONGS),
│   │                         # styles banner/carousel/grid/circles/list/WIDE,
│   │                         # per-section size, SeeAllScreen, HomeLayoutScreen (editor en
│   │                         # Settings), switch offline
│   ├── feature-library/      # LibraryScreen (vistas fijas por categoría), sort, source
│   │                         # filter, pull-to-refresh, AlbumDetail (scrollable + more-from-
│   │                         # artist + about + disc groups), ArtistDetail, GenreDetail,
│   │                         # SearchScreen
│   ├── feature-player/       # MiniPlayer (swipe = buttons, inner-only slide) +
│   │                         # NowPlaying (marquee, navigable artist/album, cover
│   │                         # gestures, drag-to-minimize, compact transport, waveform)
│   ├── feature-playlists/    # List (Server/Local/Smart) + detail (server cover or
│   │                         # 2x2 mosaic, track covers) + SongPickerSheet
│   ├── feature-downloads/    # DownloadsScreen (filtros Todo/Descargas/Caché) +
│   │                         # DownloadSheet (format/kind)
│   ├── feature-favorites/    # Tabs Songs/Albums/Artists
│   ├── feature-lyrics/       # LyricsScreen (AUTO_FOLLOW/USER_SCROLLING, waveform seek,
│   │                         # cover difuminada + acento, letras en línea LRCLIB)
│   ├── feature-share/        # ShareManager (PNG 1080 + FileProvider) + ShareSheet +
│   │                         # ShareViewModel
│   ├── feature-widget/       # Widget nativo AppWidgetProvider/RemoteViews (sin Glance):
│   │                         # MusicWidgetReceiver + WidgetRefresher + WidgetLastTrack,
│   │                         # layouts compact/full, controles play/pause/prev/next
│   └── feature-settings/     # Servers section (disconnect/add), Servidor (escaneo,
│                             # bibliotecas, shares, carpetas locales), theme, Home editor
│                             # entry, cache/storage, share format, high contrast, offline
├── provider/
│   ├── provider-api/         # MusicProvider interface (auth, capabilities, library,
│   │                         # search, playlists, favorites, rating, playback reporting,
│   │                         # continuity, radio, stream, lyrics, metadata, admin)
│   ├── provider-navidrome/   # Subsonic/OpenSubsonic client + DTOs + provider
│   ├── provider-jellyfin/    # REST client + Quick Connect + provider
│   └── provider-local/       # SAF + MediaStore scanner provider (+ sidecar .lrc)
├── gradle/libs.versions.toml # Version catalog (Kotlin 2.1.0, Compose BOM 2025.05.00,
│                             # material3 1.3.2, Media3 1.9.4, Haze 1.6.10, Ktor 3.0.2,
│                             # Room 2.6.1, DataStore 1.1.1, activity-compose 1.10.1)
└── scripts/                  # setup + verify for new machines
```

## Documentation navigation

The project docs (source of truth) live in Obsidian:
`/home/sofidev/obsidian-sofi/04_PROJECTS/music-streaming-app/` — start at `00_INDEX.md`.
`./scripts/docs_nav.sh` works offline over the Markdown files and uses the Obsidian CLI only
when Obsidian is open (e.g. `./scripts/docs_nav.sh open 05_PROVIDER_APIS`,
`./scripts/docs_nav.sh pending`, `./scripts/docs_nav.sh check`).

## Architecture

Clean Architecture + MVVM. Single source of truth: **Room cache-first** — UI reads local DB instantly; background sync refreshes from providers while preserving local play stats, favorites and ratings. Providers are pluggable via `MusicProvider`. A song/album/artist present on several providers is shown once via `mergeKey` + visual merge (only across *different* providers; two copies from the same provider are never merged).

Dynamic theming: base color chosen by user, accent extracted per-album/artist artwork (Palette API), glassmorphism surfaces on aurora background (Haze blur with RenderScript fallback on Android 10/11).

## Roadmap status (v1.2.33 stable)

| Fase | Scope | Status |
|------|-------|--------|
| 1 | Foundation: modules, DI, Navidrome connection, secure credentials | ✅ |
| 2 | Library & navigation: Room, 3 providers, Quick Connect, design system | ✅ |
| 3 | Playback: Media3 single entry point, MediaSession, mini player, NowPlaying, queue, global search, ReplayGain (Subsonic), buffer, session restore | ✅ |
| 4 | Downloads: PERMANENT + smart CACHE (LRU by reserved size), DownloadSheet Opus/MP3, WorkManager + Range resume, local-first resolver, carátulas offline | ✅ |
| 5 | Playlists + favorites (optimistic UI, smart playlists by rules, song picker) | ✅ |
| 6 | Lyrics (synced + state machine, Inter, LRCLIB, waveform) + share (image + formats + sheet) | ✅ |
| 7 | Personalization: blur, Custom color, per-section Home style/size (incl. WIDE), editor in Settings, servers mgmt, genre pages, notification w/ accent | ✅ |
| 8 | Widget nativo de inicio (`AppWidgetProvider`/`RemoteViews`, sin Glance) | ✅ |
| v2 | "Add music" extension system (Mornye-compatible registries) + remote folder sink (WebDAV/SFTP) | planned |

## Development notes for agents

- Playback: ALL origins funnel through `PlaybackController.loadMedia` — never touch ExoPlayer from UI code.
- Downloads: two kinds — `PERMANENT` (manual delete only) and `CACHE` (LRU-evicted against the reserved size); `DownloadDestination.REMOTE` is the v2 slot for the WebDAV/SFTP sink.
- UI consumes domain models (`DownloadItem`, etc.), never Room entities.
- Features must stay generic: the app ships privately by invitation to many users — never assume the maintainer's own server.
- Inter (OFL) is bundled in `core-designsystem/src/main/res/font/` and applied app-wide via `SoFiTypography`; never download fonts at runtime.
- Blur is fixed by the design system (Haze, 16dp, RenderScript fallback on API < 31). `glass_intensity` was removed from DataStore in v1.2.33.
- `getGenres()` was removed from `MusicProvider` in v1.2.33: genres are derived from Room (`LibraryRepository.observeGenres()`).

## License

**Private app with invite-based access.** Distributed exclusively through private GitHub
Releases (APK + SHA-256). Not published on Google Play or F-Droid. Full design docs are in
the project documentation (Spanish). The feature set (including the v2 extension system,
which is not store-compatible) is unrestricted thanks to this distribution model — but every
feature must stay generic: invitees each bring their own server or NAS.
