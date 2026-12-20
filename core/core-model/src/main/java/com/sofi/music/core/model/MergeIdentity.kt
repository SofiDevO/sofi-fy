package com.sofi.music.core.model

import java.text.Normalizer
import java.util.Locale

/**
 * Canonical identity of a media item across providers (visual merge).
 *
 * The same song can live on two servers (or on a server and the device) with
 * different provider ids. These keys group those copies into ONE visual entry;
 * the copies are never deleted. Duration compatibility is checked separately
 * by the repository so two versions with the same name (studio vs live) stay
 * apart.
 */
object MergeIdentity {

    private val BRACKETS = Regex("""[\(\[].*?[\)\]]""")
    private val NOISE = Regex(
        """\b(feat|ft|featuring|remaster|remastered|deluxe|edition|version|en vivo|live)\b""",
    )
    private val NON_WORD = Regex("""[^a-z0-9]+""")
    private val MARKS = Regex("""\p{Mn}+""")

    /** Lowercase, accent-free, punctuation-free form used for matching. */
    fun normalize(value: String): String {
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
        return decomposed
            .replace(MARKS, "")
            .lowercase(Locale.ROOT)
            .replace(BRACKETS, " ")
            .replace(NOISE, " ")
            .replace(NON_WORD, " ")
            .trim()
    }

    fun songKey(title: String, artist: String): String =
        normalize(title) + "|" + normalize(artist)

    fun albumKey(name: String, artist: String): String =
        normalize(name) + "|" + normalize(artist)

    fun artistKey(name: String): String = normalize(name)

    /** Two copies are the same recording when their durations are close. */
    fun durationCompatible(a: Long, b: Long): Boolean {
        if (a <= 0L || b <= 0L) return true
        val tolerance = maxOf(2_500L, (maxOf(a, b) * 0.03f).toLong())
        return kotlin.math.abs(a - b) <= tolerance
    }
}
