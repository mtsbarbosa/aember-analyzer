package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.ai.tactical.effectiveHouseOf
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** Soldiers to Flowers: one amber per Untamed creature purged from our discard pile, less the opponent's payout. */
object FlowersValuation {

    fun gain(library: CardLibrary, player: PlayerState, opponent: PlayerState): Int {
        fun flowers(side: PlayerState) = side.discard.count { id ->
            side.effectiveHouseOf(id) == House.UNTAMED && library.cardData(id, side.deck)?.type == CardType.CREATURE
        }
        return flowers(player) - flowers(opponent)
    }
}
