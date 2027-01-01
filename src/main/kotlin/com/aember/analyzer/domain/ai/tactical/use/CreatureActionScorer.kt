package com.aember.analyzer.domain.ai.tactical.use

import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.ScoredAction
import com.aember.analyzer.domain.ai.tactical.ScoringFormulas
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.dsl.CaptureEach
import com.aember.analyzer.domain.engine.dsl.CustomEffect
import com.aember.analyzer.domain.engine.dsl.Effect
import com.aember.analyzer.domain.engine.dsl.GainAmber
import com.aember.analyzer.domain.engine.dsl.LoseAmberOpponent
import com.aember.analyzer.domain.engine.dsl.RepeatCount
import com.aember.analyzer.domain.engine.dsl.StealAmber
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState

/** A creature's "Action:" or "Omni:" ability, weighed against reaping when it moves amber. */
class CreatureActionScorer(private val context: AiContext, private val reap: ReapScorer) {
    private val core = context.settings.core
    private val combat = context.settings.combat

    /** Amber an action moves: what we gain and what the opponent loses (steal, capture, loss). */
    private data class AmberSwing(val gained: Int, val taken: Int)

    fun score(game: GameState, action: UseCreatureAction): ScoredAction {
        val use = action.useType as ActionAbilityUse
        if (combat.areaActionByKills) areaValue(game, action, use.abilityId)?.let { return it }
        if (combat.creatureActionByEffect) amberValue(game, action, use.abilityId)?.let { return it }
        // Omni is often powerful; generic action abilities get a moderate tactical score
        val abilityBase = if (use.abilityId == "Omni") 1.2 else 0.9
        val rationale = "use ${action.instanceId}'s ${use.abilityId}"
        return ScoredAction(action, abilityBase * core.actionAbilityWeight, rationale)
    }

    /** Damage to several creatures: creatures destroyed and their worth, theirs minus ours. Null for other actions. */
    private fun areaValue(game: GameState, action: UseCreatureAction, abilityId: String): ScoredAction? {
        val player = game.activePlayer()
        val creature = player.creatures.firstOrNull { it.instanceId == action.instanceId } ?: return null
        val effect = context.traits.actionEffect(creature.cardId, abilityId) as? CustomEffect ?: return null
        val hit = effect.hits?.invoke(game, player) ?: return null
        val dead = hit.creatures.filter { !it.ward && it.damage + hit.damage - it.armorLeft >= it.power }
        val (ours, theirs) = dead.partition { it.controllerIndex == player.index }
        fun worth(c: InPlayCard) = 1.0 + context.creatureValue.creatureWorth(c)
        val net = theirs.sumOf(::worth) - ours.sumOf(::worth)
        return ScoredAction(
            action, if (net > 0) net * core.actionAbilityWeight else -1.0,
            "use ${creature.cardId}'s action (destroys ${theirs.size} of theirs, ${ours.size} of ours)"
        )
    }

    /** The action's value on the reap scale, or null when its effect does not move amber. */
    private fun amberValue(game: GameState, action: UseCreatureAction, abilityId: String): ScoredAction? {
        val player = game.activePlayer()
        val creature = player.creatures.firstOrNull { it.instanceId == action.instanceId } ?: return null
        val effect = context.traits.actionEffect(creature.cardId, abilityId) ?: return null
        val swing = amberSwing(effect, game, player) ?: return null
        if (swing.gained == 0 && swing.taken == 0) {
            return ScoredAction(action, 0.1, "use ${creature.cardId}'s action, nothing to gain or take")
        }
        val opponent = game.opponent()
        val cost = ForgeRules.keyCost(context.library, game, opponent)
        val denies = swing.taken > 0 && opponent.amber >= cost && opponent.amber - swing.taken < cost
        return ScoredAction(
            action, swingScore(game, swing, denies),
            "use ${creature.cardId}'s action (gain ${swing.gained}, take ${swing.taken}${if (denies) ", stops a forge" else ""})"
        )
    }

    private fun swingScore(game: GameState, swing: AmberSwing, denies: Boolean): Double {
        val captured = reap.isCaptured(game)
        val gained = swing.gained * (if (captured) combat.capturedReapValue else 1.0)
        val urgency = if (captured || swing.gained == 0) 0.0 else
            ScoringFormulas.forgeUrgency(game.activePlayer().amber, core)
        return (gained + combat.actionDenyShare * swing.taken + urgency +
            (if (denies) combat.actionForgeDenyBonus else 0.0)) * core.reapWeight
    }

    private fun amberSwing(effect: Effect, game: GameState, player: PlayerState): AmberSwing? {
        val opponent = game.opponent(player)
        return when (effect) {
            is GainAmber -> AmberSwing(effect.amount, 0)
            is StealAmber -> {
                val stolen = if (opponent.amberCannotBeStolen) 0 else minOf(effect.amount, opponent.amber)
                AmberSwing(stolen, stolen)
            }
            // "Choose an enemy creature: it captures from its own side."
            is CaptureEach -> AmberSwing(
                0, if (opponent.creatures.isEmpty()) 0 else minOf(effect.amountPerEach, opponent.amber)
            )
            is LoseAmberOpponent -> AmberSwing(0, minOf(effect.amount, opponent.amber))
            is RepeatCount -> (effect.effect as? LoseAmberOpponent)?.let {
                AmberSwing(0, minOf(it.amount * effect.count(game, player), opponent.amber))
            }
            is CustomEffect -> effect.steals?.takeIf { context.settings.cards.conditionalSteals }?.let {
                val stolen = if (opponent.amberCannotBeStolen) 0 else minOf(it(game, player), opponent.amber)
                AmberSwing(stolen, stolen)
            }
            else -> null
        }
    }
}
