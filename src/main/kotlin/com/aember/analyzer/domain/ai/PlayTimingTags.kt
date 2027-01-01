package com.aember.analyzer.domain.ai

import com.aember.analyzer.domain.model.CardKey

/**
 * When a card is best played relative to the rest of the turn. Data lives in `ai/play-timing.txt`
 * so new cards and sets only need a line there (plus a ladder A/B), not AI code.
 */
enum class PlayTiming {
    /** Pays per creature played after it (Full Moon, Hunting Witch): play it before the creatures. */
    BEFORE_CREATURES,
    /** Draws that grow the hand (Battle Fleet): play before a hand-size-discounted key cheat (Key Abduction). */
    BEFORE_KEY_CHEAT,
    /** Counts ready friendly creatures of its house: play it before reaping or fighting with them. */
    BEFORE_USE,
    /** Lets creatures fight or pays for their fights: play it before they are used, and only for a worthwhile fight. */
    BEFORE_FIGHT
}

class PlayTimingTags(private val tags: Map<String, Set<PlayTiming>> = load()) {

    fun has(cardId: String, timing: PlayTiming): Boolean = tags[CardKey.id(cardId)]?.contains(timing) == true

    fun cardsWith(timing: PlayTiming): Set<String> = tags.filterValues { timing in it }.keys

    companion object {
        const val RESOURCE = "/ai/play-timing.txt"

        fun load(): Map<String, Set<PlayTiming>> {
            val stream = PlayTimingTags::class.java.getResourceAsStream(RESOURCE) ?: return emptyMap()
            val out = mutableMapOf<String, MutableSet<PlayTiming>>()
            stream.bufferedReader().readLines().forEachIndexed { n, raw ->
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) return@forEachIndexed
                val parts = line.split(Regex("\\s+"))
                require(parts.size == 2) { "play-timing.txt line ${n + 1}: expected '<card-id> <TAG>', got '$line'" }
                val timing = runCatching { PlayTiming.valueOf(parts[1]) }.getOrNull()
                    ?: error("play-timing.txt line ${n + 1}: unknown tag '${parts[1]}'")
                out.getOrPut(parts[0]) { mutableSetOf() } += timing
            }
            return out
        }
    }
}
