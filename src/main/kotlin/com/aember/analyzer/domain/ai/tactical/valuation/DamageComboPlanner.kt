package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.ai.DamageComboTag
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState

/**
 * Spread damage and damage-based destruction are tagged (`ai/damage-combo.txt`) and bound here: the payoff
 * waits while a spread source is available and the combined result pays, the source is played (or reaped) first.
 */
class DamageComboPlanner(private val context: AiContext) {
    private val library = context.library
    private val tags = context.knowledge.damageCombo
    private val wipes = context.settings.wipes

    /** A source usable this turn: a hand card of the active house that is played, or a ready creature that reaps. */
    private data class SpreadSource(val tag: DamageComboTag.Spread, val creature: InPlayCard?)

    /** (adjustment, note) for playing [cardId], or null when no combo is involved. */
    fun adjust(game: GameState, player: PlayerState, cardId: String): Pair<Double, String>? {
        if (tags.isPayoffEach(cardId)) {
            val net = bestNet(game, player, cardId) ?: return null
            return if (net > MIN_NET) -wipes.comboWaitPenalty to "comboWait[net=${format(net)}]" else null
        }
        if (tags.isPayoffOne(cardId)) {
            if (hasDamagedEnemy(game, player) || sources(player, cardId).isEmpty() ||
                game.opponent(player).creatures.isEmpty()
            ) return null
            return -wipes.comboWaitPenalty * 0.8 to "comboWait[no damaged target]"
        }
        return firstBonus(game, player, cardId)?.let { it to "comboFirst" }
    }

    /** Bonus for using a spread source before its payoff: the played card, or the reaping creature. */
    fun firstBonus(game: GameState, player: PlayerState, cardId: String): Double? {
        val tag = tags.spread(cardId) ?: return null
        val payoffs = player.hand.filter { it != cardId && library.cardData(it, player.deck)?.house == player.activeHouse }
        val each = payoffs.filter(tags::isPayoffEach).maxOfOrNull { net(game, player, it, SpreadSource(tag, null)) }
        if (each != null && each > MIN_NET) return wipes.comboPlayBonus
        val one = payoffs.any(tags::isPayoffOne) && !hasDamagedEnemy(game, player) &&
            game.opponent(player).creatures.isNotEmpty()
        return if (one) wipes.comboPlayBonus * 0.75 else null
    }

    /** Best net of a spread followed by [payoffId], or null without a source. */
    fun bestNet(game: GameState, player: PlayerState, payoffId: String): Double? =
        sources(player, payoffId).maxOfOrNull { net(game, player, payoffId, it) }

    private fun sources(player: PlayerState, exclude: String?): List<SpreadSource> {
        val fromHand = player.hand.filter { it != exclude && library.cardData(it, player.deck)?.house == player.activeHouse }
            .mapNotNull { id -> tags.spread(id)?.takeIf { it.onPlay }?.let { SpreadSource(it, null) } }
        val onBoard = player.creatures.filter { !it.exhausted && !it.stun && it.house == player.activeHouse }
            .mapNotNull { c -> tags.spread(c.cardId)?.takeIf { it.onReap }?.let { SpreadSource(it, c) } }
        return fromHand + onBoard
    }

    /** Every creature the spread touches (or already damaged) dies, minus the chain. */
    private fun net(game: GameState, player: PlayerState, payoffId: String, source: SpreadSource): Double {
        fun dies(c: InPlayCard) = c.damage > 0 || c.armorLeft < source.tag.damage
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
