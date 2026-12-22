package com.sofi.music.core.model

/** Sort options for library queries —  */
enum class SortOption {
    NAME, ARTIST, YEAR, DATE_ADDED, DURATION, PLAY_COUNT, RATING
}

enum class SortOrder {
    ASCENDING, DESCENDING
}

/** View mode for library grids —  */
enum class ViewMode {
    GRID, LIST
}

enum class GridSize {
    SMALL, MEDIUM, LARGE
}
