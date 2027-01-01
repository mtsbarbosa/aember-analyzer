package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.House
import kotlin.math.roundToInt

/** Tags of the cards that take the opponent's amber or cut it. */
val TAKES_AMBER_TAGS = arrayOf(
    CardTag.STEALS, CardTag.CAPTURES, CardTag.STEAL_ALL_BUT, CardTag.REDUCES_AMBER,
    CardTag.OPPONENT_LOSES, CardTag.DRAINS_OPPONENT
)

/**
 * What the opponent loses if they cannot choose a house. Only public information: the table, the deck list, the
 * discard and purge piles and the size of their hand. What they hold is estimated roughly, as a person would.
 */
class HouseBanValuation(private val context: AiContext) {
    private val library = context.library

    fun choose(game: GameState, player: PlayerState): House? {
        if (!context.settings.picks.houseBanSmart) return null
        val opponent = game.opponent(player)
        val banned = opponent.deniedHousesNextTurn + EffectRegistry.bannedHouseChoices(library, game, opponent)
        val houses = opponent.deck.houses.distinct()
        val open = houses.filter { it !in banned }.ifEmpty { houses }
        val unseen = unseenCards(opponent)
        val rough = houses.associateWith { house -> (unseen.count { it.second == house } / 2.0).roundToInt() * 2 }
        val roughTotal = rough.values.sum()
        val nearForge = player.amber >= ForgeRules.keyCost(library, game, player) - 1

        fun value(house: House): Double {
            var value = opponent.creatures.filter { it.house == house }.sumOf { creatureValue(it, nearForge) }
            value += 0.7 * opponent.artifacts.count { it.house == house && has(it.cardId, CardTag.ACTION) }
            if (roughTotal > 0) value += 0.5 * opponent.hand.size * rough.getValue(house) / roughTotal
            if (nearForge && unseen.isNotEmpty()) {
                // The few cards that stop a key are worth remembering one by one.
                val stoppers = unseen.count { it.second == house && takesAmber(it.first) }
                value += 1.5 * opponent.hand.size * stoppers / unseen.size
            }
            return value
        }
        return open.maxByOrNull(::value)
    }

    /** Cards of the deck list not on the table, discarded or purged. */
    private fun unseenCards(opponent: PlayerState): List<Pair<String, House>> {
        val gone = (opponent.discard.map(CardKey::id) + opponent.purged.map(CardKey::id) +
            (opponent.creatures + opponent.artifacts).flatMap { card -> listOf(card.cardId) + card.upgrades.map { it.cardId } })
            .toMutableList()
        return opponent.deck.cards
            .flatMap { card -> List(card.count) { card.cardId to card.effectiveHouse } }
            .filterNot { gone.remove(it.first) }
    }

    private fun creatureValue(creature: InPlayCard, nearForge: Boolean): Double {
        if (creature.stun) return 0.3
        var value = 1.0
        if (has(creature.cardId, CardTag.REAP)) value += 0.5
        if (takesAmber(creature.cardId)) value += if (nearForge) 1.0 else 0.5
        return value
    }

    private fun takesAmber(cardId: String): Boolean = library.cardData(cardId)?.tags?.any(*TAKES_AMBER_TAGS) == true

    private fun has(cardId: String, tag: CardTag) = library.cardData(cardId)?.tags?.contains(tag) == true
}
