package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardTag

/**
 * Spread damage and damage-based destruction are tagged (`SPREAD_DAMAGE`, `PAYOFF_*`) and bound here: the payoff
 * waits while a spread source is available and the combined result pays, the source is played (or reaped) first.
 */
class DamageComboPlanner(private val context: AiContext) {
    private val library = context.library
    private val wipes = context.settings.wipes

    /** A source usable this turn: a hand card of the active house that is played, or a ready creature that reaps. */
    private data class SpreadSource(val damage: Int, val creature: InPlayCard?)

    fun isPayoffEach(cardId: String) = CardTag.PAYOFF_EACH in context.tags(cardId)
    fun isPayoffOne(cardId: String) = CardTag.PAYOFF_ONE in context.tags(cardId)
    fun spreadsOnReap(cardId: String) = CardTag.SPREADS_ON_REAP in context.tags(cardId)
    private fun spreadDamage(cardId: String) = context.tags(cardId).amount(CardTag.SPREAD_DAMAGE)

    /** Bonus for using a spread source before its payoff: the played card, or the reaping creature. */
    fun firstBonus(game: GameState, player: PlayerState, cardId: String): Double? {
        val damage = spreadDamage(cardId) ?: return null
        val payoffs = player.hand.filter { CardKey.id(it) != CardKey.id(cardId) && library.cardData(it, player.deck)?.house == player.activeHouse }
        val each = payoffs.filter(::isPayoffEach).maxOfOrNull { net(game, player, it, SpreadSource(damage, null)) }
        if (each != null && each > MIN_NET) return wipes.comboPlayBonus
        val one = payoffs.any(::isPayoffOne) && !hasDamagedEnemy(game, player) &&
            game.opponent(player).creatures.isNotEmpty()
        return if (one) wipes.comboPlayBonus * 0.75 else null
    }

    /** Best net of a spread followed by [payoffId], or null without a source. */
    fun bestNet(game: GameState, player: PlayerState, payoffId: String): Double? =
        sources(player, payoffId).maxOfOrNull { net(game, player, payoffId, it) }

    /** A single-target payoff has nothing to hit yet, and a spread source could give it a target. */
    fun awaitsDamage(game: GameState, player: PlayerState, payoffId: String): Boolean =
        !hasDamagedEnemy(game, player) && sources(player, payoffId).isNotEmpty() &&
            game.opponent(player).creatures.isNotEmpty()

    private fun sources(player: PlayerState, exclude: String?): List<SpreadSource> {
        val fromHand = player.hand.filter { exclude?.let { e -> CardKey.id(e) } != CardKey.id(it) && library.cardData(it, player.deck)?.house == player.activeHouse }
            .mapNotNull { id -> spreadDamage(id)?.let { SpreadSource(it, null) } }
        val onBoard = player.creatures.filter { !it.exhausted && !it.stun && it.house == player.activeHouse }
            .mapNotNull { c -> spreadDamage(c.cardId)?.takeIf { spreadsOnReap(c.cardId) }?.let { SpreadSource(it, c) } }
        return fromHand + onBoard
    }

    /** Every creature the spread touches (or already damaged) dies, minus the chain. */
    private fun net(game: GameState, player: PlayerState, payoffId: String, source: SpreadSource): Double {
        fun dies(c: InPlayCard) = c.damage > 0 || c.armorLeft < source.damage
        val enemy = game.opponent(player).creatures.filter(::dies).sumOf { context.creatureValue.creatureWorth(it) }
        val own = player.creatures.filter { it !== source.creature && dies(it) }.sumOf { context.creatureValue.creatureWorth(it) }
        return enemy - own - context.wipeValue.wipeChainCost(payoffId)
    }

    private fun hasDamagedEnemy(game: GameState, player: PlayerState) =
        game.opponent(player).creatures.any { it.damage > 0 }

    companion object {
        /** A combined result below this does not pay. */
        const val MIN_NET = 0.3
    }
}
