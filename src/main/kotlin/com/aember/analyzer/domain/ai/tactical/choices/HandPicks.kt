package com.aember.analyzer.domain.ai.tactical.choices

import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.completesGigantic
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.House

/** Which card to take, archive or throw away, as the owner ranks them. */
class HandPicks(private val context: AiContext, private val cardValue: CardPlayValuation) {
    private val library = context.library

    /**
     * 2: amber control that grows with the opponent's bank, or a key cheat the amber is close to;
     * 1: other great amber control; 0: the rest.
     */
    fun tier(id: String, game: GameState, me: PlayerState): Int {
        val tags = library.cardData(id)?.tags ?: return 0
        if (CardTag.SCALING_CONTROL in tags) return 2
        val need = context.keyCheats.keyCheatNeed(id, game, me)
        if (need != null && me.amber >= need - context.settings.keys.keyCheatHoldWindow) return 2
        return if (CardTag.GREAT_CONTROL in tags) 1 else 0
    }

    private fun highest(game: GameState, me: PlayerState, options: List<String>): String? =
        options.filter { tier(it, game, me) > 0 }
               .maxWithOrNull(compareBy<String> { tier(it, game, me) }
               .thenBy { value(it, game, me) })

    /** A high-value card, else one of the active house to play now, else one for the house held most. */
    fun take(game: GameState, me: PlayerState, options: List<String>): String? =
        highest(game, me, options)
            ?: best(game, me, options.filter { house(it, me) == me.activeHouse })
            ?: bestOfLargestHouse(game, me, options, me.hand)

    /** A high-value card to keep for later, else the best of the other house held most. */
    fun archive(game: GameState, me: PlayerState, hand: List<String>, fallback: () -> String?): String? {
        val high = hand.filter { tier(it, game, me) > 0 }
        val later = high.filter { house(it, me) != me.activeHouse }.ifEmpty { high }
        highest(game, me, later)?.let { return it }
        fallback()?.let { return it }
        val others = hand.filter { house(it, me) != me.activeHouse }.ifEmpty { hand }
        return bestOfLargestHouse(game, me, others, hand)
    }

    /** The most useless: not high value, not of the active house, from the house held least, worth least. */
    fun discard(game: GameState, me: PlayerState, hand: List<String>): String? {
        val held = hand.groupingBy { house(it, me) }.eachCount()
        return hand.minWithOrNull(
            compareBy<String> { tier(it, game, me) }
                .thenBy { context.settings.cards.giganticPair && completesGigantic(me, it) }
                .thenBy { house(it, me) == me.activeHouse }
                .thenBy { held[house(it, me)] ?: 0 }
                .thenBy { value(it, game, me) }
        )
    }

    private fun bestOfLargestHouse(
        game: GameState,
        me: PlayerState,
        options: List<String>,
        hand: List<String>
    ): String? {
        val held = hand.groupingBy { house(it, me) }.eachCount()
        return options.maxWithOrNull(
            compareBy<String> { held[house(it, me)] ?: 0 }.thenBy { value(it, game, me) }
        )
    }

    private fun best(game: GameState, me: PlayerState, options: List<String>): String? =
        options.maxByOrNull { value(it, game, me) }

    private fun value(id: String, game: GameState, me: PlayerState): Double =
        cardValue.value(id, game, me, asCopy = false)

    private fun house(id: String, me: PlayerState): House? = library.cardData(id, me.deck)?.house
}
