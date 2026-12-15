package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.ai.SituationalTag
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** What an Arise! is worth: the creatures it would bring back to be replayed. */
class AriseValuation(private val context: AiContext) {
    private val library = context.library
    private val picks = context.settings.picks

    fun replayValue(cardId: String): Double {
        val card = library.cardData(cardId) ?: return 0.0
        val playEffect = context.traits.hasPlayEffect(cardId)
        return 0.5 + 0.5 * card.amber +
                (if (playEffect) picks.ariseReplayValue else 0.0) +
                (card.power ?: 0) * 0.03
    }

    /** Creatures of the active house can be replayed this turn, the others wait for a turn of their house. */
    fun houseWorth(player: PlayerState, house: House, ids: List<String>): Double =
        ids.sumOf(::replayValue) *
                (if (house == player.activeHouse) 1.0 else picks.ariseOffHouseShare)

    /** Replay value of the best house's creatures in the discard pile, whatever the active house. */
    fun richestDiscard(player: PlayerState): Double =
        player.discard
            .mapNotNull { library.cardData(it, player.deck) }
            .filter { it.type == CardType.CREATURE }
            .groupBy { it.house }
            .maxOfOrNull { (_, cards) -> cards.sumOf { replayValue(it.id) } } ?: 0.0

    /**
     * What an Arise! played now would bring back (first), and what it would bring back after a full wipe of the
     * active house in hand has put 3+ or valuable creatures of ours in the discard pile (second).
     */
    fun worth(game: GameState, player: PlayerState): Pair<Double, Double> {
        val byHouse = mutableMapOf<House, MutableList<String>>()
        fun add(id: String, onlyCreatures: Boolean) {
            val card = library.cardData(id, player.deck) ?: return
            if (!onlyCreatures || card.type == CardType.CREATURE)
                byHouse.getOrPut(card.house) { mutableListOf() }.add(id)
        }
        fun best() = byHouse.maxOfOrNull { (house, ids) -> houseWorth(player, house, ids) } ?: 0.0
        player.discard.forEach { add(it, onlyCreatures = true) }
        val discardOnly = best()
        if (feedingWipeInHand(game, player))
            player.creatures.forEach { add(it.cardId, onlyCreatures = false) }
        return discardOnly to best()
    }

    /** A worthwhile full wipe of the active house is in hand and would leave something worth returning. */
    private fun feedingWipeInHand(game: GameState, player: PlayerState): Boolean {
        val wipeInHand = player.hand.any { id ->
            val card = library.cardData(id, player.deck) ?: return@any false
            card.house == player.activeHouse && context.wipeValue.tagFor(card) == SituationalTag.WIPE_FULL &&
                game.opponent().creatures.size >= context.settings.wipes.wipeFullMinEnemy &&
                context.wipeValue.wipeDelta(game, SituationalTag.WIPE_FULL, id) > context.wipeValue.wipeChainCost(id)
        }
        val valuable = player.creatures.any { replayValue(it.cardId) >= picks.ariseMinValue }
        return wipeInHand && (player.creatures.size >= 3 || valuable)
    }
}
