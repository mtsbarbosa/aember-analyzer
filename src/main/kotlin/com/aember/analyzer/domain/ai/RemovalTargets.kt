package com.aember.analyzer.domain.ai

import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.dsl.AnyCreature
import com.aember.analyzer.domain.engine.dsl.CustomEffect
import com.aember.analyzer.domain.engine.dsl.DamagedCreature
import com.aember.analyzer.domain.engine.dsl.Destroy
import com.aember.analyzer.domain.engine.dsl.Effect
import com.aember.analyzer.domain.engine.dsl.EnemyCreature
import com.aember.analyzer.domain.engine.dsl.FriendlyCreature
import com.aember.analyzer.domain.engine.dsl.Scope
import com.aember.analyzer.domain.engine.dsl.Sequence
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState

/** Which sides a targeted removal could hit if it resolved now. */
data class RemovalSides(
    val enemy: Boolean = false,
    val own: Boolean = false,
    /** The card sacrifices a friendly creature and there is one to give up. */
    val ownCost: Boolean = false
) {
    operator fun plus(other: RemovalSides) =
        RemovalSides(enemy || other.enemy, own || other.own, ownCost || other.ownCost)
}

object RemovalTargets {

    /**
     * True when resolving [effect] now would destroy or purge only our own creatures: it holds a removal meant
     * for the enemy (a single "destroy a creature" style target) and no enemy creature is a legal target.
     * Without [sacrificeJudged], any card that would cost us a sacrifice counts as hitting only our own.
     */
    fun onlyOwn(
        effect: Effect, game: GameState, player: PlayerState, sacrificeJudged: Boolean = true, library: CardLibrary? = null
    ): Boolean {
        // With [library], a removal that names whom it can hit is judged by those, not by which sides have creatures.
        val open = library?.let { (effect as? CustomEffect)?.targets?.invoke(it, game, player) }
        if (open != null) return open.isNotEmpty() && open.all { it.controllerIndex == player.index }
        val sides = sides(effect, game, player) ?: return false
        return !sacrificeJudged && sides.ownCost || sides.own && !sides.enemy
    }

    /** Null when [effect] holds no removal aimed at the enemy (a lone friendly destroy is a deliberate cost). */
    private fun sides(effect: Effect, game: GameState, player: PlayerState): RemovalSides? {
        val enemy = game.opponent(player).creatures
        val own = player.creatures
        return when (effect) {
            is CustomEffect -> effect.removal?.invoke(game, player)
            is Destroy -> when (val t = effect.target) {
                is DamagedCreature -> RemovalSides(enemy.any { it.damage > 0 }, own.any { it.damage > 0 })
                is EnemyCreature -> RemovalSides(enemy = enemy.isNotEmpty())
                is AnyCreature -> if (t.scope == Scope.ONE) RemovalSides(enemy.isNotEmpty(), own.isNotEmpty()) else null
                else -> null
            }
            is Sequence -> {
                val aimed = effect.effects.mapNotNull { sides(it, game, player) }
                if (aimed.isEmpty()) return null
                val cost = effect.effects.any { it is Destroy && it.target is FriendlyCreature }
                aimed.reduce(RemovalSides::plus) + RemovalSides(own = cost && own.isNotEmpty())
            }
            else -> null
        }
    }
}
