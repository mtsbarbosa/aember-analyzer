package com.aember.analyzer.domain.engine

import java.util.Optional
import java.util.concurrent.ConcurrentHashMap

/**
 * Questions about card text, answered once per text. The AI asks the same ones on every decision of every match,
 * and a card's text never changes. Only for card text: the caches are never emptied.
 */
class CardPattern(pattern: String, vararg options: RegexOption) {
    private val regex = Regex(pattern, options.toSet())
    private val found = ConcurrentHashMap<String, Optional<List<String>>>()

    /** The groups of the first match in [text] (0 is the whole match), or null when there is none. */
    fun groups(text: String): List<String>? =
        (found[text] ?: found.computeIfAbsent(text) { Optional.ofNullable(regex.find(it)?.groupValues?.toList()) })
            .orElse(null)

    fun containsMatchIn(text: String): Boolean = groups(text) != null
}

private val lowercased = ConcurrentHashMap<String, String>()

/** [lowercase] for card text, computed once per text. */
fun String.lowercaseCardText(): String = lowercased[this] ?: lowercased.computeIfAbsent(this) { it.lowercase() }
