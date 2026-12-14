package com.aember.analyzer.domain.ai

import java.util.concurrent.ConcurrentHashMap
import com.aember.analyzer.domain.engine.CardPattern
import com.aember.analyzer.domain.ai.tactical.valuation.WipeValuation
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.CardType

/**
 * Opening-hand evaluation for the mulligan decision (keyteki MulliganPrompt: once per player,
 * the hand is shuffled back and one card fewer is drawn).
 *
 * The hand is scored the way a player reads an opening: the best house we can play now, the next
 * one for the following turn and a little for the third ([HOUSE_WEIGHTS]). Each card is worth its
 * amber pips plus what its type brings early: creatures are future reapers, bigger ones survive;
 * actions and artifacts count for their effect; cards that are dead in an opening (board wipes and
 * removal with no enemy board yet, key cheats with no amber, upgrades) are discounted, but never
 * below [CYCLE_VALUE]: played or discarded with their house, they are replaced by a fresh draw.
 *
 * The decision is relative to the deck itself: the current hand is compared with the average of
 * [samples] random hands of one card fewer drawn from the whole deck. The one-card cost is part of
 * the comparison, and a consistent deck (many interchangeable cards) rarely finds a hand far below
 * its own average, while a deck that depends on a few cards does.
 */
class MulliganEvaluator(
    private val library: CardLibrary,
    private val wipes: WipeValuation,
    private val samples: Int = 300,
    /** Count the AoA key forges as dead opening cards too. */
    private val aoaKeyCheats: Boolean = true
) {

    data class Verdict(val mulligan: Boolean, val handScore: Double, val expected: Double)

    fun evaluate(hand: List<String>, deck: List<String>, margin: Double, seed: Long, owner: Deck? = null): Verdict {
        val score = handScore(hand, owner)
        if (hand.size <= 1) return Verdict(false, score, score)
        val random = java.util.Random(seed)
        val pool = (hand + deck).toMutableList()
        var total = 0.0
        repeat(samples) {
            pool.shuffle(random)
            total += handScore(pool.subList(0, hand.size - 1), owner)
        }
        val expected = total / samples
        return Verdict(score < expected - margin, score, expected)
    }

    /** [owner]: the hand's deck, so maverick cards count for the house it lists them under. */
    fun handScore(hand: List<String>, owner: Deck? = null): Double {
        val byHouse = hand.mapNotNull { if (owner == null) library.cardData(it) else library.cardData(it, owner) }
            .groupBy { it.house }
            // A card of the house we play is never worthless: played or discarded, the refill
            // replaces it with a fresh draw, so a stacked house keeps its dead cards' cycling value.
            .mapValues { (_, cards) -> cards.sumOf { maxOf(cardValue(it.id), CYCLE_VALUE) } }
            .values.sortedDescending()
        return byHouse.withIndex().sumOf { (i, v) -> v * HOUSE_WEIGHTS.getOrElse(i) { 0.0 } }
    }

    /** Asked for every card of every sampled hand, so remembered; the settings behind it do not change. */
    private val values = ConcurrentHashMap<String, Double>()

    fun cardValue(cardId: String): Double = values[cardId] ?: computeValue(cardId).also { values[cardId] = it }

    private fun computeValue(cardId: String): Double {
        val card = library.cardData(cardId) ?: return 0.0
        val text = card.text
        val base = when {
            cardId in KEY_CHEATS || (aoaKeyCheats && cardId in AOA_KEY_CHEATS) -> 0.3
            wipes.tagFor(cardId) != null -> 0.3
            card.type == CardType.CREATURE -> 1.0 + (if ((card.power ?: 0) >= 4) 0.2 else 0.0)
            card.type == CardType.UPGRADE -> 0.3
            card.type == CardType.ARTIFACT -> 0.7
            // Removal-only actions have nothing to hit in an opening.
            REMOVAL.containsMatchIn(text) && !OWN_GAIN.containsMatchIn(text) -> 0.4
            text.isBlank() -> 0.0
            else -> 0.6
        }
        return base + card.amber
    }

    companion object {
        val HOUSE_WEIGHTS = listOf(1.0, 0.5, 0.25)
        /** What a card is worth just for being cycled through the turn's refill. */
        const val CYCLE_VALUE = 0.5
        val KEY_CHEATS = setOf("key-charge", "chota-hazri", "key-of-darkness", "key-abduction", "epic-quest")
        val AOA_KEY_CHEATS = setOf("nightforge", "might-makes-right")
        private val REMOVAL = CardPattern("""(?i)\b(deal \d+<D>|destroy|purge a creature|return .* creature)""")
        private val OWN_GAIN = CardPattern("""(?i)\b(gain \d|draw|archive|steal|capture)""")
    }
}
