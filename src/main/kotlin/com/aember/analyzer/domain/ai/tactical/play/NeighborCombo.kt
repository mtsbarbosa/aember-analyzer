package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.CatalogCard

/**
 * The Ganger Chieftain and Drummernaut loop: Ganger beside Drummernaut readies it, its use returns Ganger to hand,
 * and Ganger is played again (up to the six-card limit).
 */
internal object NeighborCombo {

    fun score(context: AiContext, action: PlayCardAction, catalog: CatalogCard, player: PlayerState): Double {
        val creatures = player.creatures
        val left = action.placementIndex <= 0
        val near = if (left) creatures.first() else creatures.last()
        val far = if (left) creatures.last() else creatures.first()
        val weight = context.settings.combat.neighborPlacementWeight

        if (CardTag.READIES_NEIGHBOR in catalog.tags) {
            val gain = readyWorth(context, player, catalog, near) - readyWorth(context, player, catalog, far)
            // A ready loop partner is used first, then readied again.
            val partnerUnused = listOf(near, far).any { loops(context, catalog, it) && !it.exhausted && it.house == player.activeHouse }
            return weight * maxOf(0.0, gain) - (if (partnerUnused) 0.2 else 0.0)
        }
        val buries = creatures.size >= 2 && returnsGiants(context, near.cardId) &&
            (player.hand + player.library + player.discard).any { id ->
                context.library.cardData(id)?.tags?.contains(CardTag.READIES_NEIGHBOR) == true
            }
        return if (buries) -weight else 0.0
    }

    /** What readying [neighbor] with [card] is worth: a fight it could not make, another reap, or the loop. */
    fun readyWorth(context: AiContext, player: PlayerState, card: CatalogCard, neighbor: InPlayCard): Double {
        val offHouse = neighbor.house != player.activeHouse
        if (neighbor.stun || (!neighbor.exhausted && !offHouse)) return 0.0
        val reap = if (neighbor.exhausted && !offHouse) 0.7 else 0.0
        val loop = if (loops(context, card, neighbor)) 2.0 else 0.0
        return 0.3 + reap + loop
    }

    fun loops(context: AiContext, card: CatalogCard, neighbor: InPlayCard) =
        returnsGiants(context, neighbor.cardId) && card.traits.any { it.equals("giant", ignoreCase = true) }

    fun returnsGiants(context: AiContext, cardId: String) =
        context.library.cardData(cardId)?.tags?.contains(CardTag.RETURNS_GIANT) == true
}
