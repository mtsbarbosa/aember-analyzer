package com.aember.analyzer.domain.ai.tactical.use

import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.ScoredAction
import com.aember.analyzer.domain.ai.tactical.ScoringFormulas
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.ai.tactical.valuation.DamageComboPlanner
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState

class ReapScorer(private val context: AiContext, private val combo: DamageComboPlanner) {
    private val settings = context.settings

    fun score(game: GameState, action: UseCreatureAction): ScoredAction {
        val player = game.activePlayer()
        val captured = isCaptured(game)
        // While Dimension Door is up a reap only takes from the opponent: with an empty bank it pays nothing.
        val nothingToSteal = settings.combat.reapStealTiming && player.reapAmberStolenFromOpponent &&
            (game.opponent().amber == 0 || game.opponent().amberCannotBeStolen)
        val amberValue = if (nothingToSteal) 0.0 else if (captured) settings.combat.capturedReapValue else 1.0
        val urgency = if (captured || nothingToSteal) 0.0 else ScoringFormulas.forgeUrgency(player.amber, settings.core)
        val bankRisk = if (!settings.keys.bankRestraint || captured) 0.0 else
            context.controlCards.bankExposurePenalty(game, player, 1)
        val comboReap = comboFirst(game, player, action.instanceId)
        val score = (amberValue + urgency - bankRisk + comboReap) * settings.core.reapWeight
        val rationale = buildString {
            append("reap (amber=${player.amber}, urgency=${format(urgency)}")
            if (captured) append(", captured")
            if (bankRisk > 0) append(", bankRisk=${format(bankRisk)}")
            if (comboReap > 0) append(", comboFirst=${format(comboReap)}")
            append(")")
        }
        return ScoredAction(action, score, rationale)
    }

    /** An opposing Ether Spider captures the amber of every reap: it is stored on the spider, not gained. */
    fun isCaptured(game: GameState): Boolean = settings.combat.captureAwareReap &&
        game.opponent().creatures.any { context.library.scriptFor(it.cardId).capturesOpponentAmberGains() }

    /** A reaping spread-damage creature goes before its payoff. */
    private fun comboFirst(game: GameState, player: PlayerState, instanceId: String): Double {
        if (!settings.wipes.damagerCombo) return 0.0
        val reaper = player.creatures.firstOrNull { it.instanceId == instanceId } ?: return 0.0
        if (context.knowledge.damageCombo.spread(reaper.cardId)?.onReap != true) return 0.0
        return combo.firstBonus(game, player, reaper.cardId) ?: 0.0
    }
}
