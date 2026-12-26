// SPDX-License-Identifier: GPL-3.0-or-later

package com.retrobrax.vox.nlu

import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** A song of the unit's own library. [artist] is empty when nobody knows it. */
data class Track(val title: String, val artist: String, val path: String) {
    /** The title without "(Ao Vivo)", "[Remastered 2010]": what people say, and what we say back. */
    val shortTitle: String = if ('(' in title || '[' in title) title.replace(BRACKETS, " ").trim().ifEmpty { title } else title

    /** "Tempo Perdido, Legião Urbana", for the reply. */
    val spoken: String get() = if (artist.isEmpty()) shortTitle else "$shortTitle, $artist"

    companion object {
        private val BRACKETS = Regex("""\s*[(\[][^)\]]*[)\]]\s*""")
        private val EXTENSION = Regex("""\.(?:mp3|m4a|aac|flac|ogg|opus|wav|wma|ape)$""", RegexOption.IGNORE_CASE)

        // "01 Song", "01-Song", "12 - Song", "12. Song"; not "99 Red Balloons" or "7-Eleven".
        private val TRACK_NUMBER = Regex("""^(?:0\d{1,2}(?=\D)|\d{1,3}(?=\s*[-.)]\s))\s*[-.)]*\s*""")
        private const val UNKNOWN = "<unknown>"
        private const val SEPARATOR = " - "

        /** Tidies a library row. Files without tags carry it all in the name: "01 - Artist - Song.mp3". */
        fun of(title: String?, artist: String?, path: String): Track {
            val given = title.orEmpty().ifBlank { path.substringAfterLast('/') }
            val bare = given.replace(EXTENSION, "").replace('_', ' ').trim()
            val name = if (bare.firstOrNull()?.isDigit() == true) bare.replace(TRACK_NUMBER, "").ifEmpty { bare } else bare
            val by = artist.orEmpty().trim().takeUnless { it.equals(UNKNOWN, ignoreCase = true) }.orEmpty()
            if (by.isNotEmpty() || SEPARATOR !in name) return Track(name, by, path)
            return Track(name.substringAfter(SEPARATOR).trim(), name.substringBefore(SEPARATOR).trim(), path)
        }
    }
}

/**
 * Finds the song meant by "toca …" in the unit's library: by title, by artist, or both in any
 * order ("tempo perdido da legião urbana"). It tolerates mishearing ("metálica" → Metallica) and
 * split words ("cold play" → Coldplay). An artist's name alone picks one of their songs at random.
 */
object MusicMatcher {
    /** How much of what was said a song has to explain (1.0 = all of it). */
    const val THRESHOLD = 0.75

    /** Two words this alike are the same word, misheard. */
    private const val SAME_WORD = 0.7

    /** What was said weighs this much; the rest goes to how much of the name was said, so "Amor" beats "Amor I Love You". */
    private const val SAID_WEIGHT = 0.8

    private class Scored(val track: Track, val song: Double, val artist: Double)

    fun best(spoken: String, library: List<Track>, random: Random = Random.Default): Track? {
        val query = TextNormalizer.fold(spoken)
        if (query.isEmpty()) return null
        val asked = Asked(query)
        val artists = HashMap<String, Pair<String, Double>>()
        val scored = library.map { track ->
            val (artist, artistScore) = artists.getOrPut(track.artist) { TextNormalizer.fold(track.artist).let { it to asked.score(it) } }
            Scored(track, songScore(asked, track, artist), artistScore)
        }
        val song = scored.maxWithOrNull(compareBy({ it.song }, { -it.track.title.length })) ?: return null
        val byArtist = scored.maxOf { it.artist }
        // "Black Sabbath" is a band before it is that band's song.
        if (byArtist > 0 && byArtist >= song.song) return scored.filter { it.artist == byArtist }.random(random).track
        return song.track.takeIf { song.song > 0 }
    }

    private fun songScore(asked: Asked, track: Track, artist: String): Double {
        val titles = if (track.shortTitle == track.title) listOf(track.title) else listOf(track.title, track.shortTitle)
        return titles.maxOf {
            val title = TextNormalizer.fold(it)
            if (artist.isEmpty()) asked.score(title) else max(asked.score(title), asked.score("$title $artist"))
        }
    }

    /**
     * What was said, ready to be compared with a whole library: each word of it is compared
     * once ([alike]), since names share most of theirs, and Android runs this code uncompiled
     * the first time.
     */
    private class Asked(query: String) {
        private val words = query.split(' ')
        private val letters = words.sumOf { it.length }
        private val joined = words.joinToString("")
        private val joinedCounts = counts(joined)
        private val seen = HashMap<String, DoubleArray>()

        /** How well [name] (folded) answers what was said: 1.0 the same, 0.0 below [THRESHOLD]. */
        fun score(name: String): Double {
            if (name.isEmpty()) return 0.0
            val names = name.split(' ')
            val alike = names.map(::alike)
            // The share of what was said that the name has, by letters: "da", "by" hardly count.
            val said = words.indices.sumOf { w -> words[w].length * alike.maxOf { it[w] } } / letters
            if (said < THRESHOLD) return whole(name)
            val covered = names.indices.sumOf { n -> names[n].length * alike[n].max() } / names.sumOf { it.length }
            return max(whole(name), said * SAID_WEIGHT + covered * (1 - SAID_WEIGHT))
        }

        /** [word] against each word said; 0.0 where they aren't the same word. */
        private fun alike(word: String): DoubleArray = seen.getOrPut(word) {
            DoubleArray(words.size) { similarity(words[it], word).takeIf { s -> s >= SAME_WORD } ?: 0.0 }
        }

        /** Letter by letter without the spaces, for words the recognizer split or joined. */
        private fun whole(name: String): Double {
            val other = name.replace(" ", "")
            val longest = max(joined.length, other.length)
            // Cheap first: letters they don't share are letters to change.
            if (min(joined.length, other.length) < longest * THRESHOLD || shared(other) < longest * THRESHOLD) return 0.0
            return similarity(joined, other).takeIf { it >= THRESHOLD } ?: 0.0
        }

        private fun shared(other: String): Int {
            val left = joinedCounts.copyOf()
            return other.count { c -> left[c.code and MASK]-- > 0 }
        }

        private fun counts(text: String) = IntArray(MASK + 1).also { n -> text.forEach { n[it.code and MASK]++ } }
    }

    private const val MASK = 0x7F

    /** 1.0 the same; 0.0 when the lengths alone rule out [SAME_WORD]. */
    private fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val longest = max(a.length, b.length)
        if (min(a.length, b.length) < longest * SAME_WORD) return 0.0
        return 1.0 - AppMatcher.levenshtein(a, b).toDouble() / longest
    }
}
