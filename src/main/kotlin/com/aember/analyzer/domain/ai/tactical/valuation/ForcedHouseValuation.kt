package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.House

/**
 * The house to force on the opponent (Control the Weak): the one they get the least out of. Only public information, read
 * as a person would: what the house can do from the table, and a guess at what they hold of it, which is little right
 * after they called it. The discard pile gets a quick look, not a count.
 */
class ForcedHouseValuation(private val context: AiContext) {

    fun choose(game: GameState, player: PlayerState): House? {
        if (!context.settings.picks.forcedHouseSmart) return null
        val opponent = game.opponent(player)
        val houses = opponent.deck.houses.distinct()
        val weights = houses.associateWith { handWeight(opponent, it) }
        val totalWeight = weights.values.sum()

        fun value(house: House): Double {
            val board = opponent.creatures.filter { it.house == house }.sumOf(::creatureValue) +
                opponent.artifacts.filter { it.house == house }.sumOf(::artifactValue)
            val held = opponent.hand.size * weights.getValue(house) / totalWeight
            return context.settings.picks.forcedHouseBoardWeight * board + AMBER_PER_HELD_CARD * held
        }
        return houses.minByOrNull(::value)
    }

    private fun handWeight(opponent: PlayerState, house: House): Double {
        val listed = opponent.deck.cards.filter { it.effectiveHouse == house }
        val ids = listed.map { it.cardId }.toSet()
        val discarded = when (opponent.discard.count { CardKey.id(it) in ids }) {
            in 0..2 -> 1.0
            in 3..6 -> 4.5
            else -> 8.0
        }
        val onTable = (opponent.creatures + opponent.artifacts).count { it.cardId in ids }
        val left = (listed.sumOf { it.count } - onTable - discarded).coerceAtLeast(1.0)
        return if (house == opponent.lastChosenHouse) left * JUST_CALLED else left
    }

    private fun creatureValue(creature: InPlayCard): Double {
        if (creature.stun) return 0.0
        var value = 1.0
        if (has(creature.cardId, CardTag.REAP)) value += if (has(creature.cardId, CardTag.GAIN)) 1.0 else 0.3
        if (movesAmber(creature.cardId)) value += 0.5
        return value
    }

    private fun artifactValue(artifact: InPlayCard): Double = when {
        !has(artifact.cardId, CardTag.ACTION) -> 0.0
        has(artifact.cardId, CardTag.GAIN) || movesAmber(artifact.cardId) -> 0.8
        else -> 0.3
    }

    private fun movesAmber(cardId: String) = has(cardId, CardTag.STEALS) || has(cardId, CardTag.CAPTURES)

    private fun has(cardId: String, tag: CardTag) = context.library.cardData(cardId)?.tags?.contains(tag) == true

    private companion object {
        /** A locked turn made about this much more amber per card held of the named house. */
        const val AMBER_PER_HELD_CARD = 0.55
        /** Right after calling a house a player holds about a third of what they hold of another. */
        const val JUST_CALLED = 0.35
    }
}
