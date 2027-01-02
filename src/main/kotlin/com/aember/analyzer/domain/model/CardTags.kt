package com.aember.analyzer.domain.model

import java.util.EnumMap

/** The tags of one card, some with a number ("STEAL=2"). */
data class CardTags(private val values: Map<CardTag, Int?> = emptyMap()) {

    operator fun contains(tag: CardTag): Boolean = values.containsKey(tag)

    fun amount(tag: CardTag): Int? = values[tag]

    fun any(vararg tags: CardTag): Boolean = tags.any { it in this }

    val all: Set<CardTag> get() = values.keys

    /** A copy with [tag] set, with [amount] when it has one. */
    fun with(tag: CardTag, amount: Int? = null): CardTags = CardTags(values + (tag to amount))

    fun without(tag: CardTag): CardTags = CardTags(values - tag)

    companion object {
        val NONE = CardTags()

        /** Parses "STEAL=2" style words. */
        fun of(words: List<String>): CardTags {
            val values = EnumMap<CardTag, Int?>(CardTag::class.java)
            for (word in words) {
                values[CardTag.valueOf(word.substringBefore('='))] =
                    word.substringAfter('=', "").takeIf { it.isNotEmpty() }?.toInt()
            }
            return CardTags(values)
        }
    }
}

/**
 * `catalog/card-tags.txt`: one line per catalog card, "<card-id> [TAG ...]". A card with nothing to say still has a
 * line, so a card nobody has looked at is noticed. "!TAG" records that a suggested tag was reviewed and rejected.
 */
object CardTagFile {
    const val RESOURCE = "/catalog/card-tags.txt"

    /** The words after each card id, rejections included. */
    val lines: Map<String, List<String>> by lazy {
        val stream = CardTagFile::class.java.getResourceAsStream(RESOURCE) ?: error("missing resource $RESOURCE")
        parse(stream.bufferedReader().readLines())
    }

    /** The words of each line by card id; '#' starts a comment. */
    fun parse(text: List<String>): Map<String, List<String>> =
        text.map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
            .map { it.split(' ').filter(String::isNotEmpty) }
            .associate { it.first() to it.drop(1) }

    /** The tags of a line's words; a rejected "!TAG" is not one. */
    fun tagsOf(words: List<String>): CardTags = CardTags.of(words.filterNot { it.startsWith("!") })

    private val tags: Map<String, CardTags> by lazy {
        lines.mapValues { (_, words) -> tagsOf(words) }
    }

    fun of(cardId: String): CardTags = tags[cardId] ?: CardTags.NONE
}
