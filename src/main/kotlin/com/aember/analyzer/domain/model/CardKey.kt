package com.aember.analyzer.domain.model

/** A bonus icon on a card; [code] is how it is written in a [CardKey], [word] how Master Vault names it. */
enum class BonusIcon(val code: Char, val word: String) {
    AMBER('a', "amber"),
    CAPTURE('c', "capture"),
    DAMAGE('d', "damage"),
    DRAW('r', "draw"),
    /** Not printed on Mass Mutation cards: what Scrivener Favian turns a capture icon into. */
    STEAL('s', "steal");

    companion object {
        fun ofWord(word: String): BonusIcon? = entries.firstOrNull { it.word == word.lowercase() }
        fun ofCode(code: Char): BonusIcon? = entries.firstOrNull { it.code == code }
    }
}

/**
 * How a copy of a card is written in a zone (deck, hand, discard, archives, purged): the card id, followed by `#` and
 * the enhancement icons when the copy carries any (`infomorph#rr`). A copy without enhancements is the plain id, so
 * decks of sets without enhancements hold plain ids only. A card in play keeps the plain id as its `cardId` and this
 * as its `key`: anything that moves it back into a zone must write the key, or the copy loses its icons.
 */
object CardKey {
    private const val SEPARATOR = '#'
    /** Between the two halves of a gigantic creature in play: its key names both ([compose]). */
    private const val HALVES = '+'

    /** The card id of [key]; for a composed gigantic creature, the id of its bottom half. */
    fun id(key: String): String {
        var at = 0
        while (at < key.length && key[at] != SEPARATOR && key[at] != HALVES) at++
        return if (at == key.length) key else key.substring(0, at)
    }

    /** The key of the gigantic creature made of these two copies, for as long as it is in play. */
    fun compose(bottomKey: String, topKey: String): String = "$bottomKey$HALVES$topKey"

    /** The copies [key] stands for: two for a composed gigantic creature, else itself. */
    fun parts(key: String): List<String> = if (isComposed(key)) key.split(HALVES) else listOf(key)

    fun isComposed(key: String): Boolean = key.indexOf(HALVES) >= 0

    /** The key of a copy of [cardId] enhanced with [enhancements] (Master Vault's words, in order). */
    fun of(cardId: String, enhancements: List<String>): String {
        val codes = enhancements.mapNotNull { BonusIcon.ofWord(it)?.code }
        return if (codes.isEmpty()) cardId else "$cardId$SEPARATOR${codes.joinToString("")}"
    }

    /** A key with a suffix but no icons; used to check that nothing compares keys where it means card ids. */
    fun neutral(key: String): String = if (key.indexOf(SEPARATOR) < 0) "$key$SEPARATOR" else key

    /** The enhancement icons of [key], without the printed amber of the card. */
    fun enhancements(key: String): List<BonusIcon> {
        // a gigantic creature's icons are its top half's
        val part = key.substringAfter(HALVES)
        val at = part.indexOf(SEPARATOR)
        if (at < 0) return emptyList()
        return (at + 1 until part.length).mapNotNull { BonusIcon.ofCode(part[it]) }
    }
}

/** Removes the first copy of [cardId] from this zone and returns it as the zone wrote it (a [CardKey]). */
fun MutableList<String>.takeCard(cardId: String): String? {
    val at = indexOfFirst { CardKey.id(it) == cardId }
    return if (at < 0) null else removeAt(at)
}

/** Whether this zone holds a copy of [cardId]. */
fun Iterable<String>.holdsCard(cardId: String): Boolean = any { CardKey.id(it) == cardId }

/** How many copies of [cardId] this zone holds. */
fun Iterable<String>.countCard(cardId: String): Int = count { CardKey.id(it) == cardId }
