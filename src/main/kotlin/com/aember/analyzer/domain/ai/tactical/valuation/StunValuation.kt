package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House

/**
 * Which house a "stun each creature of a chosen house" card (Blinding Light) should name. A stunned creature loses
 * its next use, so every creature that is not stunned already costs its owner [AISettings.wipes] `stunUseValue` plus a
 * share of its power; the house is the one with the biggest enemy loss minus own loss. Public information only.
 */
class StunValuation(private val settings: AISettings) {

    /** [enemy] and [own] are the stun cost of [house] for each side; [house] has no creature when it was only picked to hurt nobody. */
    data class Pick(val house: House, val enemy: Double, val own: Double) {
        val net get() = enemy - own
    }

    fun best(game: GameState, player: PlayerState): Pick {
        val opponent = game.players[1 - player.index]
        val present = (player.creatures + opponent.creatures).map { it.house }.toSet()
        val options = present.map { house ->
            Pick(house, cost(opponent.creatures, house), cost(player.creatures, house))
        }
        // A house with no creature at all hurts nobody: better than any house that costs us more than them.
        val empty = House.entries.firstOrNull { it !in present }?.let { Pick(it, 0.0, 0.0) }
        return (options + listOfNotNull(empty)).maxWithOrNull(compareBy<Pick>({ it.net }, { -it.own }))
            ?: Pick(House.entries.first(), 0.0, 0.0)
    }

    private fun cost(creatures: List<InPlayCard>, house: House): Double = creatures
        .filter { it.house == house && !it.stun }
        .sumOf { settings.wipes.stunUseValue + settings.wipes.stunPowerShare * it.power }
}
