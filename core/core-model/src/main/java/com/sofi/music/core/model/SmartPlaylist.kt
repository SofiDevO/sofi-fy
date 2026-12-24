package com.sofi.music.core.model

import kotlinx.serialization.Serializable

/** Fields of the local Room cache a smart playlist can filter on. */
@Serializable
enum class SmartField {
    RATING,
    FAVORITE,
    PLAY_COUNT,
    LAST_PLAYED_DAYS,
    DATE_ADDED_DAYS,
    GENRE,
    YEAR,
    ARTIST,
}

@Serializable
enum class SmartOperator {
    /** Value is an Int threshold (field >= value). */
    GTE,
    /** Value is an Int threshold (field <= value). */
    LTE,
    /** Value is a String that must match exactly. */
    EQ,
    /** Values in [SmartRule.values] (comma-separated match). */
    IN,
    /** lastPlayed is null or older than N days. */
    NOT_PLAYED_SINCE,
    /** dateAdded is within the last N days. */
    ADDED_WITHIN,
}

@Serializable
data class SmartRule(
    val field: SmartField,
    val op: SmartOperator,
    val value: String = "",
    val values: List<String> = emptyList(),
)

@Serializable
enum class RuleCombinator { AND, OR }

@Serializable
data class SmartRuleSet(
    val combinator: RuleCombinator = RuleCombinator.AND,
    val rules: List<SmartRule> = emptyList(),
)

/** A local, always-updated view. Never synced to a server. */
data class SmartPlaylist(
    val id: String,
    val name: String,
    val description: String?,
    val rules: SmartRuleSet,
    val songs: List<Song> = emptyList(),
)
