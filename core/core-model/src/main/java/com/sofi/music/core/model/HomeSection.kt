package com.sofi.music.core.model

/**
 * Home page personalization (UC-09 / Fase 7).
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
    ;

    /** Styles that make sense for this content type. */
    fun allowedStyles(): List<HomeSectionStyle> = when (this) {
        FEATURED -> listOf(HomeSectionStyle.BANNER, HomeSectionStyle.CAROUSEL)
        CONTINUE_LISTENING -> listOf(HomeSectionStyle.CAROUSEL, HomeSectionStyle.LIST)
        FAVORITE_ARTISTS, RANDOM_ARTISTS ->
            listOf(HomeSectionStyle.ROUND, HomeSectionStyle.CAROUSEL, HomeSectionStyle.LIST)
        RECENTLY_ADDED, FAVORITE_ALBUMS ->
            listOf(HomeSectionStyle.CAROUSEL, HomeSectionStyle.GRID, HomeSectionStyle.BANNER, HomeSectionStyle.LIST)
        RECENTLY_PLAYED, TOP_SONGS -> listOf(HomeSectionStyle.LIST, HomeSectionStyle.CAROUSEL)
        PLAYLISTS -> listOf(HomeSectionStyle.CAROUSEL, HomeSectionStyle.GRID, HomeSectionStyle.LIST)
        GENRES -> listOf(HomeSectionStyle.GRID, HomeSectionStyle.CAROUSEL, HomeSectionStyle.LIST)
    }
}

enum class HomeSectionStyle(val label: String) {
    BANNER("Banner"),
    CAROUSEL("Carrusel"),
    GRID("Cuadrícula"),
    ROUND("Círculos"),
    LIST("Lista"),
}

data class HomeSection(
    val type: HomeSectionType,
    val style: HomeSectionStyle,
    val enabled: Boolean = true,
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

    /** Dependency-free codec: "TYPE,STYLE,0|1;..." — keeps DataStore simple. */
    fun encode(): String = sections.joinToString(";") { section ->
        "${section.type.name},${section.style.name},${if (section.enabled) 1 else 0}"
    }

    companion object {
        val defaults: HomeSectionConfig = HomeSectionConfig(
            listOf(
                HomeSection(HomeSectionType.FEATURED, HomeSectionStyle.BANNER),
                HomeSection(HomeSectionType.CONTINUE_LISTENING, HomeSectionStyle.CAROUSEL),
                HomeSection(HomeSectionType.FAVORITE_ARTISTS, HomeSectionStyle.ROUND),
                HomeSection(HomeSectionType.RANDOM_ARTISTS, HomeSectionStyle.ROUND, enabled = false),
                HomeSection(HomeSectionType.RECENTLY_ADDED, HomeSectionStyle.CAROUSEL),
                HomeSection(HomeSectionType.FAVORITE_ALBUMS, HomeSectionStyle.GRID),
                HomeSection(HomeSectionType.RECENTLY_PLAYED, HomeSectionStyle.LIST),
                HomeSection(HomeSectionType.TOP_SONGS, HomeSectionStyle.LIST),
                HomeSection(HomeSectionType.PLAYLISTS, HomeSectionStyle.CAROUSEL, enabled = false),
                HomeSection(HomeSectionType.GENRES, HomeSectionStyle.GRID, enabled = false),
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
                HomeSection(type, style, pieces[2].trim() == "1")
            }
            if (parsed.isEmpty()) return defaults
            // Append sections introduced by a newer app version without a migration.
            val known = parsed.map { it.type }.toSet()
            return HomeSectionConfig(parsed + defaults.sections.filter { it.type !in known })
        }
    }
}
