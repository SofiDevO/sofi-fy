# sofi-fy 🎵

Android music streaming client for **Navidrome** (Subsonic/OpenSubsonic), **Jellyfin** and **local files**. Jetpack Compose + Material 3, glassmorphism UI with dynamic per-album accent colors. Min SDK 29 (Android 10+).

## Setup

```bash
./scripts/setup_development_no_sudo.sh   # JDK17 (SDKMAN), Android SDK, tools
source ~/.bashrc
./scripts/verify_setup.sh                # environment check
./gradlew assembleDebug
```

## Project structure (Fase 2)

```
├── app/                      # Entry point: MainActivity, NavHost, glass bottom bar,
│                             # MusicApplication (Hilt), PlaybackService (Media3, Fase 3)
├── core/
│   ├── core-common/          # Result sealed class, safeApiCall
│   ├── core-model/           # Pure domain: Song/Album/Artist/Genre/Playlist/Provider,
│   │                         # SyncState, Credentials, QueryParams, SortOption, ViewMode
│   ├── core-network/         # Base Ktor client + Json (Hilt module)
│   ├── core-database/        # Room v1: entities, LibraryDao (cache-first,
│   │                         # sort SQL, DB-first search, stats), mappers, DI
│   ├── core-datastore/       # CredentialStore (EncryptedSharedPreferences),
│   │                         # SettingsStore (base theme)
│   ├── core-providers/       # ★ ProviderManager (multi-provider registry, session
│   │                         # restore) + LibraryRepository (sync w/ stats
│   │                         # preservation, optimistic favorite/rating)
│   ├── core-media/           # Media3 (Fase 3)
│   ├── core-ui/              # ArtworkColorExtractor (Palette dynamic accent),
│   │                         # DynamicAccentState, CoverImage (Coil3)
│   └── core-designsystem/    # BaseTheme presets, SoFiTheme, AuroraBackground,
│                             # GlassSurface/Chip/IconButton, SectionHeader
├── feature/
│   ├── feature-auth/         # Provider setup: Navidrome/Jellyfin/Local, API key,
│   │                         # Jellyfin Quick Connect, session auto-restore
│   ├── feature-home/         # Greeting, featured card, recently added, top songs
│   ├── feature-library/      # Tabs (albums/artists/songs/genres), grid/list, sort,
│   │                         # source filter, pull-to-refresh, album/artist detail
│   │                         # with per-artwork accent
│   └── feature-* (player, playlists, downloads, favorites, lyrics,
│                  share, settings)  # Fases 3-7
├── provider/
│   ├── provider-api/         # MusicProvider interface (auth, library, search,
│   │                         # playlists, favorites, rating, stream)
│   ├── provider-navidrome/   # Subsonic client + DTOs + provider
│   ├── provider-jellyfin/    # REST client + Quick Connect + provider
│   └── provider-local/       # MediaStore scanner provider
├── gradle/libs.versions.toml # Version catalog (Kotlin 2.1, Compose BOM, Media3, Ktor 3)
└── scripts/                  # setup + verify for new machines
```

## Architecture

Clean Architecture + MVVM. Single source of truth: **Room cache-first** — UI reads local DB instantly; background sync refreshes from providers while preserving local play stats, favorites and ratings. Providers are pluggable via `MusicProvider`.

Dynamic theming: base color chosen by user, accent extracted per-album/artist artwork (Palette API), glassmorphism surfaces on aurora background.

## Roadmap status

| Fase | Scope | Status |
|------|-------|--------|
| 1 | Foundation: modules, DI, Navidrome connection, secure credentials | ✅ |
| 2 | Library & navigation: Room, 3 providers, Quick Connect, design system | ✅ |
| 3 | Playback: Media3, MediaSession, mini player, gapless, ReplayGain, buffer | ⏭ next |
| 4 | Downloads: Opus default + MP3 option (download sheet), WorkManager | |
| 5 | Playlists + favorites (optimistic UI, smart playlists) | |
| 6 | Lyrics + share | |
| 7 | Personalization | |
| 8 | Glance widgets | |
| v2 | "Add music": extension system (Mornye-style registries), SAF destinations | planned |

## License

**Private app with invite-based access.** Distributed exclusively through private GitHub
Releases (APK + SHA-256). Not published on Google Play or F-Droid. Full design docs are in
the project documentation (Spanish). The feature set (including the v2 extension system,
which is not store-compatible) is unrestricted thanks to this distribution model — but every
feature must stay generic: invitees each bring their own server or NAS.
