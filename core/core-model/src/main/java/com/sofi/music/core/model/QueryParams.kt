package com.sofi.music.core.model

/** Parameters for library queries (source filter, sort, view mode) — UC-02 */
data class QueryParams(
    val providerIds: List<String> = emptyList(),   // empty = all providers (source filter)
    val sort: SortOption = SortOption.NAME,
    val order: SortOrder = SortOrder.ASCENDING,
    val genre: String? = null,
    val yearFrom: Int? = null,
    val yearTo: Int? = null,
    val limit: Int? = null,
)

enum class SortOption {
    NAME, ARTIST, YEAR, DATE_ADDED, DURATION, PLAY_COUNT, RATING
}

enum class SortOrder {
    ASCENDING, DESCENDING
}

/** View mode for library grids — UC-02 / UC-09 */
enum class ViewMode {
    GRID, LIST
}

enum class GridSize {
    SMALL, MEDIUM, LARGE
}
