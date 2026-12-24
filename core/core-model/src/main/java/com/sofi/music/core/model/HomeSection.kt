package com.sofi.music.core.model

/**
 * Home page personalization.
 *
 * Each section can be enabled/disabled, reordered and rendered with a
 * different visual style (banner, carousel, grid, round artists, list) —
 * the same set of patterns Symfonium exposes.
 */
enum class HomeSectionType(val title: String) {
    FEATURED("Destacado"),
    CONTINUE_LISTENING("Continuar escuchando"),
    FAVORITE_ARTISTS("Artistas favoritos"),
    RANDOM_ARTISTS("Artistas aleatorios"),
    RECENTLY_ADDED("Añadidos recientemente"),
    FAVORITE_ALBUMS("Álbumes favoritos"),
    RECENTLY_PLAYED("Escuchado recientemente"),
    TOP_SONGS("Más reproducidas"),
    PLAYLISTS("Listas de reproducción"),
    GENRES("Géneros"),
    RANDOM_ALBUMS("Álbumes aleatorios"),
    FAVORITE_SONGS("Pistas favoritas"),
    TOP_RATED("Mejor valoradas"),
    RECOMMENDED("Recomendado para ti"),
    SMART_PLAYLISTS("Smart playlists"),
    LOCAL_MUSIC("Música local"),
    ;

    /** Styles that make sense for this content type. */
    fun allowedStyles(): List<HomeSectionStyle> = when (this) {
        FEATURED -> listOf(HomeSectionStyle.BANNER, HomeSectionStyle.CAROUSEL, HomeSectionStyle.WIDE)
        CONTINUE_LISTENING -> listOf(HomeSectionStyle.CAROUSEL, HomeSectionStyle.LIST, HomeSectionStyle.WIDE)
        FAVORITE_ARTISTS, RANDOM_ARTISTS ->
            listOf(HomeSectionStyle.ROUND, HomeSectionStyle.CAROUSEL, HomeSectionStyle.LIST, HomeSectionStyle.WIDE)
        RECENTLY_ADDED, FAVORITE_ALBUMS ->
            listOf(
                HomeSectionStyle.CAROUSEL,
                HomeSectionStyle.GRID,
                HomeSectionStyle.BANNER,
                HomeSectionStyle.LIST,
                HomeSectionStyle.WIDE,
            )
        RECENTLY_PLAYED, TOP_SONGS -> listOf(HomeSectionStyle.LIST, HomeSectionStyle.CAROUSEL, HomeSectionStyle.WIDE)
        PLAYLISTS -> listOf(HomeSectionStyle.CAROUSEL, HomeSectionStyle.GRID, HomeSectionStyle.LIST, HomeSectionStyle.WIDE)
        GENRES -> listOf(HomeSectionStyle.GRID, HomeSectionStyle.CAROUSEL, HomeSectionStyle.LIST)
        RANDOM_ALBUMS -> listOf(HomeSectionStyle.CAROUSEL, HomeSectionStyle.GRID, HomeSectionStyle.LIST, HomeSectionStyle.WIDE)
        FAVORITE_SONGS, LOCAL_MUSIC ->
            listOf(HomeSectionStyle.LIST, HomeSectionStyle.CAROUSEL, HomeSectionStyle.WIDE)
        /** Top rated mixes songs + albums, so all styles are allowed. */
        TOP_RATED -> listOf(
            HomeSectionStyle.LIST,
            HomeSectionStyle.CAROUSEL,
            HomeSectionStyle.GRID,
            HomeSectionStyle.WIDE,
            HomeSectionStyle.BANNER,
        )
        RECOMMENDED -> listOf(
            HomeSectionStyle.SPOTLIGHT,
            HomeSectionStyle.LIST,
            HomeSectionStyle.CAROUSEL,
            HomeSectionStyle.WIDE,
        )
        SMART_PLAYLISTS -> listOf(
            HomeSectionStyle.MINIMAL,
            HomeSectionStyle.CAROUSEL,
            HomeSectionStyle.GRID,
            HomeSectionStyle.LIST,
        )
    }
}

enum class HomeSectionStyle(val label: String) {
    BANNER("Banner"),
    CAROUSEL("Carrusel"),
    GRID("Cuadrícula"),
    ROUND("Círculos"),
    LIST("Lista"),

    /** Landscape cards with artwork + overlaid metadata (Symfonium). */
    WIDE("Ancho"),

    /** Bold, full-bleed artwork spotlight with gradient scrim and play CTA. */
    SPOTLIGHT("Destacada"),

    /** Small minimal tile: square artwork, essential text, no decoration. */
    MINIMAL("Minimal"),
}

/** Density/size of a section's cards. */
enum class HomeSectionSize(
    val label: String,
    /** Grid columns. */
    val gridColumns: Int,
    /** Card width for carousel/banner lists, in dp. */
    val cardWidthDp: Int,
    /** Diameter of circular artist bubbles, in dp. */
    val circleDp: Int,
    /** Cover/artwork size used by list rows, in dp. */
    val rowCoverDp: Int,
) {
    COMPACT("Compacto", gridColumns = 3, cardWidthDp = 120, circleDp = 84, rowCoverDp = 40),
    REGULAR("Normal", gridColumns = 2, cardWidthDp = 150, circleDp = 104, rowCoverDp = 52),
    LARGE("Grande", gridColumns = 1, cardWidthDp = 190, circleDp = 124, rowCoverDp = 64),
}

data class HomeSection(
    val type: HomeSectionType,
    val style: HomeSectionStyle,
    val enabled: Boolean = true,
    val size: HomeSectionSize = HomeSectionSize.REGULAR,
)

data class HomeSectionConfig(val sections: List<HomeSection>) {

    val enabledSections: List<HomeSection> get() = sections.filter { it.enabled }

    fun move(index: Int, delta: Int): HomeSectionConfig {
        val target = index + delta
        if (index !in sections.indices || target !in sections.indices) return this
        val next = sections.toMutableList()
        val item = next.removeAt(index)
        next.add(target, item)
        return copy(sections = next)
    }

    fun update(type: HomeSectionType, transform: (HomeSection) -> HomeSection): HomeSectionConfig =
        copy(sections = sections.map { if (it.type == type) transform(it) else it })

    /**
     * Dependency-free codec: "TYPE,STYLE,0|1,SIZE;..." — keeps DataStore simple.
     * Older 3-field strings (pre-size) still decode with the default size.
     */
    fun encode(): String = sections.joinToString(";") { section ->
        "${section.type.name},${section.style.name},${if (section.enabled) 1 else 0},${section.size.name}"
    }

    companion object {
        val defaults: HomeSectionConfig = HomeSectionConfig(
            listOf(
                HomeSection(HomeSectionType.FEATURED, HomeSectionStyle.BANNER),
                HomeSection(HomeSectionType.RECOMMENDED, HomeSectionStyle.SPOTLIGHT),
                HomeSection(HomeSectionType.CONTINUE_LISTENING, HomeSectionStyle.CAROUSEL),
                HomeSection(HomeSectionType.FAVORITE_ARTISTS, HomeSectionStyle.ROUND),
                HomeSection(HomeSectionType.RANDOM_ARTISTS, HomeSectionStyle.ROUND, enabled = false),
                HomeSection(HomeSectionType.RECENTLY_ADDED, HomeSectionStyle.CAROUSEL),
                HomeSection(HomeSectionType.FAVORITE_ALBUMS, HomeSectionStyle.GRID),
                HomeSection(HomeSectionType.RECENTLY_PLAYED, HomeSectionStyle.LIST),
                HomeSection(HomeSectionType.TOP_SONGS, HomeSectionStyle.LIST),
                HomeSection(HomeSectionType.SMART_PLAYLISTS, HomeSectionStyle.MINIMAL),
                HomeSection(HomeSectionType.PLAYLISTS, HomeSectionStyle.CAROUSEL, enabled = false),
                HomeSection(HomeSectionType.GENRES, HomeSectionStyle.GRID, enabled = false),
                HomeSection(HomeSectionType.RANDOM_ALBUMS, HomeSectionStyle.CAROUSEL, enabled = false),
                HomeSection(HomeSectionType.FAVORITE_SONGS, HomeSectionStyle.LIST, enabled = false),
                HomeSection(HomeSectionType.TOP_RATED, HomeSectionStyle.LIST, enabled = false),
                // Only renders when the local library actually has songs.
                HomeSection(HomeSectionType.LOCAL_MUSIC, HomeSectionStyle.LIST),
            ),
        )

        fun decode(raw: String?): HomeSectionConfig {
            if (raw.isNullOrBlank()) return defaults
            val parsed = raw.split(";").mapNotNull { part ->
                val pieces = part.split(",")
                if (pieces.size < 3) return@mapNotNull null
                val type = HomeSectionType.entries.firstOrNull { it.name == pieces[0].trim() }
                    ?: return@mapNotNull null
                val style = HomeSectionStyle.entries.firstOrNull { it.name == pieces[1].trim() }
                    ?: return@mapNotNull null
                // Optional 4th field keeps configs saved before working.
                val size = pieces.getOrNull(3)
                    ?.let { rawSize -> HomeSectionSize.entries.firstOrNull { it.name == rawSize.trim() } }
                    ?: HomeSectionSize.REGULAR
                HomeSection(type, style, pieces[2].trim() == "1", size)
            }
            if (parsed.isEmpty()) return defaults
            // Append sections introduced by a newer app version without a migration.
            val known = parsed.map { it.type }.toSet()
            return HomeSectionConfig(parsed + defaults.sections.filter { it.type !in known })
        }
    }
}
