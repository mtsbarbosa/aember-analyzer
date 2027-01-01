package com.aember.analyzer.domain.ai.tactical

import com.aember.analyzer.domain.model.holdsCard
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState

/** Binate Rupture doubles both pools; Interdimensional Graft takes what the opponent has left after forging. */
class GraftCombo(context: AiContext) {
    private val library = context.library
    private val cards = context.settings.cards

    /** Graft in hand can follow a Binate Rupture played now, and the two together pay. */
    fun binatePays(game: GameState, me: PlayerState): Boolean {
        if (!cards.graftCombo || !graftFollows(me)) return false
        val opponent = game.opponent(me)
        val theirCost = ForgeRules.keyCost(library, game, opponent)
        // Already able to forge: doubling only adds to what they will hand over.
        if (opponent.amber >= theirCost) return true
        val surplus = opponent.amber * 2 - theirCost
        // Giving them a key is worth it only when it gets us one.
        return surplus >= 0 && me.amber * 2 + surplus >= ForgeRules.keyCost(library, game, me)
    }

    /** The opponent forges next turn and leaves something behind: the amber Graft takes. */
    fun surplus(game: GameState, me: PlayerState): Int {
        val opponent = game.opponent(me)
        return opponent.amber - ForgeRules.keyCost(library, game, opponent)
    }

    private fun graftFollows(me: PlayerState) =
        me.hand.holdsCard(GRAFT) && library.cardData(GRAFT, me.deck)?.house == me.activeHouse

    companion object {
        const val GRAFT = "interdimensional-graft"
    }
}
