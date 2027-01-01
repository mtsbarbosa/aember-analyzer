package com.aember.analyzer.domain.model

/**
 * The gigantic creatures: two cards that are only played together. The bottom half carries the power, armor, keywords
 * and traits; the top half (keyteki's id suffix `2`) carries the bonus icons.
 */
object Gigantic {
    private val bottoms = setOf("deusillus", "niffle-kong", "ultra-gravitron")

    /** Every half's card id. */
    val halves: Set<String> = bottoms + bottoms.map { "${it}2" }

    fun isHalf(cardId: String): Boolean = cardId in halves

    fun isTop(cardId: String): Boolean = cardId in halves && cardId !in bottoms

    fun otherHalf(cardId: String): String = if (cardId in bottoms) "${cardId}2" else cardId.removeSuffix("2")

    /**
     * What of [keys], cards of one zone, can be put into play: every other card as it is, and each gigantic creature
     * whose two halves are both there as one composed key. A lone half is left out.
     */
    fun assemble(keys: List<String>): List<String> {
        val halvesLeft = keys.filter { isHalf(CardKey.id(it)) }.toMutableList()
        val composed = mutableListOf<String>()
        halvesLeft.filter { !isTop(CardKey.id(it)) }.forEach { bottom ->
            val top = halvesLeft.firstOrNull { CardKey.id(it) == otherHalf(CardKey.id(bottom)) } ?: return@forEach
            halvesLeft.remove(top)
            composed += CardKey.compose(bottom, top)
        }
        return keys.filter { !isHalf(CardKey.id(it)) } + composed
    }
}
