package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.ai.tactical.effectiveHouseOf
import com.aember.analyzer.domain.ai.PlayTiming
import com.aember.analyzer.domain.ai.SituationalTag
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.completesGigantic
import com.aember.analyzer.domain.ai.tactical.ScoredAction
import com.aember.analyzer.domain.ai.tactical.ScoringFormulas
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.ai.tactical.valuation.ControlCardValuation
import com.aember.analyzer.domain.ai.tactical.valuation.DamageComboPlanner
import com.aember.analyzer.domain.engine.action.DiscardAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState

/**
 * Discards pick the least valuable card: every reason to keep a card lowers the score of discarding it
 * (and a reason to be rid of it raises it).
 */
class DiscardScorer(private val context: AiContext, private val combo: DamageComboPlanner) {
    private companion object {
        const val ABDUCTION_KEEP = 10.0
    }

    private val library = context.library
    private val settings = context.settings

    fun score(game: GameState, action: DiscardAction): ScoredAction {
        val me = game.activePlayer()
        val id = CardKey.id(action.cardId)
        val cheatNeed = context.keyCheats.keyCheatNeed(id, game, me)
        val cheatHold = keyCheatHold(me, cheatNeed)
        val conditional = context.controlCards.conditionalCard(id, game, me)
            ?.takeIf { settings.keys.conditionalHold || it.ownSwitch }

        // Added in this order: the floating-point total depends on it.
        var keep = wipeHeld(me, id)
        if (cheatHold > 0) keep += cheatHold
        keep += readyCountHold(me, id)
        if (settings.picks.mimicryHold && id == "mimicry") keep += settings.picks.mimicryKeep
        keep -= leaveStealFodder(game, me, id)
        keep -= deadWipeFodder(game, me, id)
        if (conditional != null && !conditional.useful && conditional.worthHolding) keep += settings.keys.conditionalHoldKeep
        keep += epicQuestKeep(me, id)
        keep += abductionKeep(game, me)
        keep += giganticKeep(me, id)

        val reason = reason(id, me, keep, cheatHold, cheatNeed, conditional)
        return ScoredAction(action, settings.core.discardWeight - keep, reason + wipeNote(game, id))
    }

    /** A complete gigantic creature is not broken up. */
    private fun giganticKeep(me: PlayerState, id: String): Double =
        if (settings.cards.giganticPair && completesGigantic(me, id)) 1.0 else 0.0

    /** With a Key Abduction forge there to be had, every card in hand counts toward it: nothing is thrown away. */
    private fun abductionKeep(game: GameState, me: PlayerState): Double {
        val combo = context.abduction
        return if (combo.active(me) && combo.ready(game, me)) ABDUCTION_KEEP else 0.0
    }

    /** Epic Quest plan: goal-house cards are the count the Omni needs, not fodder. */
    private fun epicQuestKeep(me: PlayerState, id: String): Double {
        val quest = context.epicQuest
        if (!settings.keys.epicQuestStock || !quest.active(me) || id == "epic-quest") return 0.0
        return if (me.effectiveHouseOf(id) == quest.goal?.house) settings.keys.epicQuestKeep else 0.0
    }

    /** Situational full wipes are kept while other cards of their house are in hand (the house is coming back). */
    private fun wipeHeld(me: PlayerState, id: String): Double {
        if (!settings.wipes.situationalValuation || context.wipeValue.tagFor(id) != SituationalTag.WIPE_FULL) return 0.0
        val house = library.cardData(id, me.deck)?.house ?: return 0.0
        return if (context.wipeValue.houseComesBack(me, house, excludeCardId = id)) settings.wipes.wipeKeepValue else 0.0
    }

    /** Key cheats wait in hand while the amber on hand is close to what they need. */
    private fun keyCheatHold(me: PlayerState, need: Int?): Double {
        if (need == null) return 0.0
        val close = context.keyCheats.holdsKeyCheatsAlways(me) || me.amber >= need - settings.keys.keyCheatHoldWindow
        return if (close) settings.keys.keyCheatKeepValue else 0.0
    }

    /** A ready-count card waits for the creatures already on board to ready again instead of being thrown away. */
    private fun readyCountHold(me: PlayerState, id: String): Double {
        if (!settings.cards.useCountTiming || !context.knowledge.playTiming.has(id, PlayTiming.BEFORE_USE)) return 0.0
        val house = library.cardData(id, me.deck)?.house
        return if (me.creatures.any { it.house == house }) settings.cards.readyCountKeep else 0.0
    }

    private fun leaveStealFodder(game: GameState, me: PlayerState, id: String): Double {
        if (!settings.cards.leaveStealGate) return 0.0
        val penalty = ScoringFormulas.leaveStealPenalty(
            context.traits.leaveStealTax(id), game.opponent(me).amber, me.amber, settings.cards
        )
        return if (penalty > 0) settings.cards.leaveStealDiscard else 0.0
    }

    /** A soft chain wipe that kills too little and has no combo is preferred as fodder. */
    private fun deadWipeFodder(game: GameState, me: PlayerState, id: String): Double {
        val wipes = settings.wipes
        if (!wipes.damagerCombo || !wipes.situationalValuation) return 0.0
        if (context.wipeValue.wipeChainCost(id) <= 0 || context.wipeValue.tagFor(id) != SituationalTag.WIPE_SOFT) return 0.0
        val comboNet = if (context.knowledge.damageCombo.isPayoffEach(id)) combo.bestNet(game, me, id) else null
        val dead = context.wipeValue.wipeDelta(game, SituationalTag.WIPE_SOFT, id) <= context.wipeValue.wipeChainCost(id) &&
            (comboNet == null || comboNet <= DamageComboPlanner.MIN_NET)
        return if (dead) wipes.deadChainWipeDiscard else 0.0
    }

    private fun reason(
        id: String,
        me: PlayerState,
        keep: Double,
        cheatHold: Double,
        cheatNeed: Int?,
        conditional: ControlCardValuation.ConditionalCard?
    ): String = when {
        conditional != null -> "discard $id (conditional card, ${conditional.note}, keepValue=${format(keep)})"
        cheatHold > 0 -> "discard $id (holds key cheat: amber ${me.amber}, needs $cheatNeed, keepValue=${format(keep)})"
        keep > 0 -> "discard $id (keepValue=${format(keep)})"
        else -> "discard"
    }

    private fun wipeNote(game: GameState, id: String): String {
        if (!settings.wipes.situationalValuation || context.wipeValue.tagFor(id) == null) return ""
        val me = game.activePlayer()
        val enemy = game.player(1 - me.index)
        val impact = context.wipeValue.wipeImpact(id, game)
        val hits = impact?.let { ", hitsEnemy=${format(it.first)} hitsOwn=${format(it.second)}" }.orEmpty()
        return " $id wipe[creatures own=${me.creatures.size} enemy=${enemy.creatures.size}$hits]"
    }
}
