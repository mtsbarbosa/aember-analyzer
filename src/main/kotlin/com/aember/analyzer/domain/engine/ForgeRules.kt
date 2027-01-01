package com.aember.analyzer.domain.engine

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState

/**
 * Computes the current forge cost for a player, including static key-cost
 * modifiers projected by cards in play (e.g., Jammer Pack, Titan Mechanic).
 */
object ForgeRules {

    const val BASE_KEY_COST = 6

    /** Waking Nightmare: owed by whoever forges during the marked player's turn, counted at that moment. */
    fun nightmareCost(game: GameState): Int {
        val copies = game.activePlayer().keyCostPerDisCreatureNextTurn
        if (copies == 0) return 0
        return copies * game.players.sumOf { p -> p.creatures.count { it.house == House.DIS } }
    }

    fun keyCost(library: CardLibrary, game: GameState, player: PlayerState): Int {
        // The modifier only changes when the engine settles the state (recalculate / endMainPhase clear
        // the cache), so within one decision it is constant: read it once and reuse it.
        val modifier = player.keyCostModifierCache
            ?: EffectRegistry.keyCostModifier(library, game, player).also { player.keyCostModifierCache = it }
        return BASE_KEY_COST + modifier
    }
}
