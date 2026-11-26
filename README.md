# sofi-fy 🎵

Android music streaming client for **Navidrome** (Subsonic/OpenSubsonic), **Jellyfin** and **local files**. Jetpack Compose + Material 3, glassmorphism UI with dynamic per-album accent colors. Min SDK 29 (Android 10+).

## Setup

```bash
./scripts/setup_development_no_sudo.sh   # JDK17 (SDKMAN), Android SDK, tools
source ~/.bashrc
./scripts/verify_setup.sh                # environment check
./gradlew assembleDebug
```

## Project structure (v1.0.0)

```
├── app/                      # Entry point: MainActivity, MusicApp (NavHost, glass bottom
│                             # bar), MusicApplication (Hilt + Coil cover cache), AppViewModel
│                             # (LOADING/NEEDS_AUTH/READY), navigation/Destinations
│                             # (auth/add_music/home/library/see_all/album/artist/genre/
│                             # search/now_playing/downloads/favorites/playlists/settings)
├── core/
│   ├── core-common/          # Result sealed class, safeApiCall
│   ├── core-model/           # Pure domain: Song/Album (+description)/Artist/Genre/
│   │                         # Playlist/Provider, SyncState, Credentials, QueryParams,
│   │                         # SortOption, ViewMode, HomeSection (Type/Style incl. WIDE,
│   │                         # Size), Lyrics, PlayableTrack (+artistId), SmartPlaylist
│   ├── core-network/         # Base Ktor client + Json (Hilt module)
│   ├── core-database/        # Room v4 (MIGRATION_1_2 downloads, 2_3 smart_playlists +
│   │                         # sync_queue, 3_4 album description): LibraryDao
│   │                         # (cache-first, sort SQL, DB-first search, stats),
│   │                         # DownloadDao, PlaylistDao, mappers, DI
│   ├── core-datastore/       # CredentialStore (EncryptedSharedPreferences),
│   │                         # SettingsStore (base_theme, normalize_volume,
│   │                         # cache_limit_mb default 2048, download_format OPUS,
│   │                         # share_text_format, glass_intensity stored but unused
│   │                         # (blur fixed), high_contrast, custom_base_color,
│   │                         # home_sections)
│   ├── core-providers/       # ★ ProviderManager (multi-provider registry, session
│   │                         # restore, removeProvider) + LibraryRepository (sync w/ stats
│   │                         # preservation, optimistic favorite/rating,
│   │                         # refreshAlbumDescription + stripHtmlTags) +
│   │                         # PlaylistRepository (optimistic + sync queue) +
│   │                         # DownloadRepository (PERMANENT/CACHE LRU) + LyricsRepository
│   ├── core-media/           # PlaybackController (single entry point, addToQueue),
│   │                         # PlayerHolder (ExoPlayer singleton, buffers 30s/120s,
│   │                         # onPlayerError retry + preload), MusicPlaybackService
│   │                         # (+ AccentMediaNotificationProvider: MediaStyle,
│   │                         # stop action, lock screen, track accent),
│   │                         # PlaybackPersistence, StreamUrlResolver (local-first)
│   ├── core-ui/              # ArtworkColorExtractor (Palette dynamic accent +
│   │                         # DynamicAccentState.playbackAccent), CoverImage (Coil3,
│   │                         # stable cache key, sizeHint downsampling)
│   └── core-designsystem/    # BaseTheme presets, SoFiTheme (Inter typography),
│                             # AuroraBackground, GlassSurface/Chip/IconButton,
│                             # SectionHeader, ActionSheet (ModalBottomSheet menus),
│                             # RatingStars (swipe + half-star), EqualizerBars
├── feature/
│   ├── feature-auth/         # AddMusicScreen (first-run) + AuthScreen (IME-safe) +
│   │                         # AuthViewModel (isImporting loader, instant navigate,
│   │                         # sync in background), Jellyfin Quick Connect,
│   │                         # session auto-restore
│   ├── feature-home/         # Sections (featured/continue/random/recent/top/fav/
│   │                         # playlists/genres + RANDOM_ALBUMS + FAVORITE_SONGS),
│   │                         # styles banner/carousel/grid/circles/list/WIDE,
│   │                         # per-section size, SeeAllScreen (see_all/{type}),
│   │                         # HomeLayoutScreen (editor lives in Settings)
│   ├── feature-library/      # Category landing (Symfonium-style) → grids/lists,
│   │                         # sort, source filter, pull-to-refresh, AlbumDetail
│   │                         # (scrollable + more-from-artist + about + disc groups)
│   │                         # / ArtistDetail / GenreDetail (genre/{name}) / Search
│   ├── feature-player/       # MiniPlayer (swipe = buttons, inner-only slide) +
│   │                         # NowPlaying (marquee, navigable artist/album, cover
│   │                         # gestures, drag-to-minimize, compact transport)
│   ├── feature-playlists/    # List (Server/Local/Smart) + detail (server cover or
│   │                         # 2x2 mosaic, track covers, actions under cover) +
│   │                         # SongPickerSheet (add + create new)
│   ├── feature-downloads/    # DownloadsScreen + DownloadSheet (format/kind)
│   ├── feature-favorites/    # Tabs Songs/Albums/Artists
│   ├── feature-lyrics/       # LyricsScreen (AUTO_FOLLOW/USER_SCROLLING state
│   │                         # machine, Inter 18/22sp, accent gradient + blur halos)
│   ├── feature-share/        # ShareManager (PNG 1080 + FileProvider) + ShareSheet
│   │                         # (format chips + preview)
│   └── feature-settings/     # Servers section (disconnect/add), theme, Home editor
│                             # entry, cache/storage, share format, high contrast
├── provider/
│   ├── provider-api/         # MusicProvider interface (auth, library, search,
│   │                         # playlists, favorites, rating, stream, lyrics,
│   │                         # getAlbumDescription)
│   ├── provider-navidrome/   # Subsonic client + DTOs + provider (getAlbumInfo2 notes,
│   │                         # replayGain=track, stable cover URLs)
│   ├── provider-jellyfin/    # REST client + Quick Connect + provider (Overview →
│   │                         # description, Likes → favorites, rating local-only)
│   └── provider-local/       # MediaStore scanner provider (runtime permissions)
├── gradle/libs.versions.toml # Version catalog (Kotlin 2.1.0, Compose BOM 2024.11.00,
│                             # material3 1.3.1, Media3 1.9.4, Haze 1.5.4, Ktor 3.0.2,
│                             # Room 2.6.1, DataStore 1.1.1)
└── scripts/                  # setup + verify for new machines
```

## Architecture

Clean Architecture + MVVM. Single source of truth: **Room cache-first** — UI reads local DB instantly; background sync refreshes from providers while preserving local play stats, favorites and ratings. Providers are pluggable via `MusicProvider`.

Dynamic theming: base color chosen by user, accent extracted per-album/artist artwork (Palette API), glassmorphism surfaces on aurora background.

## Roadmap status (v1.0.0 stable)

| Fase | Scope | Status |
|------|-------|--------|
| 1 | Foundation: modules, DI, Navidrome connection, secure credentials | ✅ |
| 2 | Library & navigation: Room, 3 providers, Quick Connect, design system | ✅ |
| 3 | Playback: Media3 single entry point, MediaSession, mini player, NowPlaying, queue, global search, ReplayGain (Subsonic), buffer, session restore | ✅ |
| 4 | Downloads: PERMANENT + smart CACHE (LRU by reserved size), DownloadSheet Opus/MP3, WorkManager + Range resume, local-first resolver | ✅ |
| 5 | Playlists + favorites (optimistic UI, smart playlists by rules, song picker) | ✅ |
| 6 | Lyrics (synced + state machine, Inter) + share (image + formats + sheet) | ✅ |
| 7 | Personalization: fixed blur, Custom color, per-section Home style/size (incl. WIDE), editor in Settings, servers mgmt, genre pages, notification w/ accent | ✅ |
| 8 | Glance widgets | ⬜ pending (only dep declared) |
| v2 | "Add music" extension system (Mornye-compatible registries) + remote folder sink (WebDAV/SFTP) | planned |

Quality gates pending on physical devices: gestures, Custom-theme contrast, thermal behavior, long SeeAll lists; download-playlist fix (P0-49) and multi-disc headers (P0-50) shipped in v1.0.0 awaiting on-device confirmation.

## Development notes for agents

- Playback: ALL origins funnel through `PlaybackController.loadMedia` — never touch ExoPlayer from UI code.
- Downloads: two kinds — `PERMANENT` (manual delete only) and `CACHE` (LRU-evicted against the reserved size); `DownloadDestination.REMOTE` is the v2 slot for the WebDAV/SFTP sink.
- UI consumes domain models (`DownloadItem`, etc.), never Room entities.
- Features must stay generic: the app ships privately by invitation to many users — never assume the maintainer's own server.
- Inter (OFL) is bundled in `core-designsystem/src/main/res/font/` and applied app-wide via `SoFiTypography`; never download fonts at runtime.
- Blur is fixed by the design system (Haze, 16dp): `glass_intensity` remains stored in SettingsStore but is not applied.

## License

**Private app with invite-based access.** Distributed exclusively through private GitHub
Releases (APK + SHA-256). Not published on Google Play or F-Droid. Full design docs are in
the project documentation (Spanish). The feature set (including the v2 extension system,
which is not store-compatible) is unrestricted thanks to this distribution model — but every
feature must stay generic: invitees each bring their own server or NAS.
