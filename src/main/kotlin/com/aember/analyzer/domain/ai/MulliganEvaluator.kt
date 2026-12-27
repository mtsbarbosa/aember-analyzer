package com.aember.analyzer.domain.ai

import com.aember.analyzer.domain.model.CardTag
import java.util.concurrent.ConcurrentHashMap
import com.aember.analyzer.domain.ai.tactical.valuation.WipeValuation
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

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
    private val aoaKeyCheats: Boolean = true,
    private val wcKeyCheats: Boolean = true
) {

    data class Verdict(val mulligan: Boolean, val handScore: Double, val expected: Double)

    fun evaluate(hand: List<String>, deck: List<String>, margin: Double, seed: Long, owner: Deck? = null): Verdict {
        val score = handScore(hand, owner)
        if (hand.size <= 1) return Verdict(false, score, score)
        val random = java.util.Random(seed)
        // Cards are looked up once, then shuffled: a shuffle depends only on the list's size and the random source,
        // so these are the hands that shuffling the card ids would give.
        val pool = (hand + deck).mapTo(ArrayList()) { scored(it, owner) }
        val houses = DoubleArray(House.entries.size)
        var total = 0.0
        repeat(samples) {
            pool.shuffle(random)
            total += weigh(pool, hand.size - 1, houses)
        }
        val expected = total / samples
        return Verdict(score < expected - margin, score, expected)
    }

    /** [owner]: the hand's deck, so maverick cards count for the house it lists them under. */
    fun handScore(hand: List<String>, owner: Deck? = null): Double =
        weigh(hand.map { scored(it, owner) }, hand.size, DoubleArray(House.entries.size))

    /** A card as the hand score counts it; [house] is -1 for a card the catalog does not know. */
    private class Scored(val house: Int, val value: Double)

    private fun scored(cardId: String, owner: Deck?): Scored {
        val card = (if (owner == null) library.cardData(cardId) else library.cardData(cardId, owner)) ?: return Scored(-1, 0.0)
        // A card of the house we play is never worthless: played or discarded, the refill
        // replaces it with a fresh draw, so a stacked house keeps its dead cards' cycling value.
        return Scored(card.house.ordinal, maxOf(cardValue(card.id), CYCLE_VALUE))
    }

    /** The first [count] of [cards]: the three best houses, weighted. [houses] is scratch space, one slot per house. */
    private fun weigh(cards: List<Scored>, count: Int, houses: DoubleArray): Double {
        houses.fill(0.0)
        for (i in 0 until count) {
            val card = cards[i]
            if (card.house >= 0) houses[card.house] += card.value
        }
        var first = 0.0
        var second = 0.0
        var third = 0.0
        for (sum in houses) {
            if (sum > first) { third = second; second = first; first = sum }
            else if (sum > second) { third = second; second = sum }
            else if (sum > third) third = sum
        }
        return first * HOUSE_WEIGHTS[0] + second * HOUSE_WEIGHTS[1] + third * HOUSE_WEIGHTS[2]
    }

    /** Asked for every card of every sampled hand, so remembered; the settings behind it do not change. */
    private val values = ConcurrentHashMap<String, Double>()

    fun cardValue(cardId: String): Double = values[cardId] ?: computeValue(cardId).also { values[cardId] = it }

    private fun computeValue(cardId: String): Double {
        val card = library.cardData(cardId) ?: return 0.0
        val base = when {
            KeyCheat.of(cardId, aoaKeyCheats, wcKeyCheats) != null -> 0.3
            wipes.tagFor(cardId) != null -> 0.3
            card.type == CardType.CREATURE -> 1.0 + (if ((card.power ?: 0) >= 4) 0.2 else 0.0)
            card.type == CardType.UPGRADE -> 0.3
            card.type == CardType.ARTIFACT -> 0.7
            // Removal-only actions have nothing to hit in an opening.
            card.tags.any(CardTag.DEALS_DAMAGE, CardTag.DESTROY, CardTag.PURGES_CREATURE, CardTag.RETURNS_CREATURE) &&
                !card.tags.any(
                    CardTag.GAINS_AMOUNT, CardTag.DRAW, CardTag.ARCHIVE, CardTag.STEALS, CardTag.CAPTURES
                ) -> 0.4
            card.text.isBlank() -> 0.0
            else -> 0.6
        }
        return base + card.amber
    }

    companion object {
        val HOUSE_WEIGHTS = listOf(1.0, 0.5, 0.25)
        /** What a card is worth just for being cycled through the turn's refill. */
        const val CYCLE_VALUE = 0.5
    }
}
