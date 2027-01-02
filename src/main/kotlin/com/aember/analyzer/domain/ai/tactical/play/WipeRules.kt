package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.ai.SituationalTag
import com.aember.analyzer.domain.ai.tactical.effectiveHouseOf
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.DamageComboPlanner
import com.aember.analyzer.domain.engine.dsl.CardsOfHousePlayedThisTurn
import com.aember.analyzer.domain.engine.dsl.Conditional
import com.aember.analyzer.domain.model.CardType

/** Board-wide effects: wipes, bounces and what feeds on them. */
internal class WipeRules(private val arise: AriseValuation, private val combo: DamageComboPlanner) {

    /** A bounce that releases captured amber or strips a capture engine. */
    val bounce = PlayRule { play ->
        if (!play.settings.wipes.bounceCaptured) return@PlayRule null
        val bonus = play.context.wipeValue.bounceValue(play.cardId, play.game)
        Adjustment(bonus, if (bonus != 0.0) "bounce=${format(bonus)}" else null)
    }

    /**
     * Arise! has no amber pip and always costs a chain: with no creature in the discard pile it is dead weight
     * (owner: discarded quite often).
     */
    val emptyArise = PlayRule { play ->
        val picks = play.settings.picks
        if (!picks.ariseDiscardWhenDead || !play.context.traits.isAriseCard(play.cardId)) return@PlayRule null
        val (now, withWipe) = arise.worth(play.game, play.player)
        val penalty = when {
            withWipe < picks.ariseMinValue -> picks.ariseEmptyPenalty   // dead card: discard it
            now < picks.ariseMinValue -> picks.ariseWaitPenalty         // only good after the wipe: wipe first
            else -> 0.0
        }
        Adjustment(-penalty, if (penalty > 0.0) "deadArise=${format(penalty)}" else null)
    }

    /**
     * The first turn of the game takes one card, and no creature is out yet: a wipe spent there does nothing but
     * give its amber.
     */
    val opening = PlayRule { play ->
        val penalty = play.settings.cards.openingWipePenalty
        if (penalty <= 0.0 || play.game.turn != 1 || play.context.wipeValue.tagFor(play.catalog) == null) return@PlayRule null
        if (play.player.creatures.isNotEmpty() || play.opponent.creatures.isNotEmpty()) return@PlayRule null
        Adjustment(-penalty, "openingWipe -${format(penalty)}", wastesCard = true)
    }

    /**
     * Waste avoidance (Phase 6a): wiping while our own board is worth more than the enemy's throws the card
     * away; into an empty enemy board it is a pure waste.
     */
    val waste = PlayRule { play ->
        val wipes = play.settings.wipes
        if (!wipes.situationalValuation) return@PlayRule null
        val tag = play.context.wipeValue.tagFor(play.catalog) ?: return@PlayRule null
        val penalty = if (wipes.wipeWasteAvoidance) wastePenalty(play, tag) else 0.0
        Adjustment(-penalty, wasteNote(play, penalty), wastesCard = penalty > 0)
    }

    /** A spread source goes first, its payoff waits for it. */
    val damageCombo = PlayRule { play ->
        if (!play.settings.wipes.damagerCombo) return@PlayRule null
        comboValue(play)?.let { (adjust, note) ->
            Adjustment(adjust, "$note adj=${format(adjust)}")
        }
    }

    /** A payoff waits for its spread source; the source gets a bonus for going first. */
    private fun comboValue(play: PlayContext): Pair<Double, String>? {
        val tags = play.context.knowledge.damageCombo
        val wait = play.settings.wipes.comboWaitPenalty
        if (tags.isPayoffEach(play.cardId)) {
            val net = combo.bestNet(play.game, play.player, play.cardId) ?: return null
            return if (net > DamageComboPlanner.MIN_NET) -wait to "comboWait[net=${format(net)}]" else null
        }
        if (tags.isPayoffOne(play.cardId)) {
            if (!combo.awaitsDamage(play.game, play.player, play.cardId)) return null
            return -wait * 0.8 to "comboWait[no damaged target]"
        }
        return combo.firstBonus(play.game, play.player, play.cardId)?.let { it to "comboFirst" }
    }

    private fun wastePenalty(play: PlayContext, tag: SituationalTag): Double {
        if (omniReachable(play)) return 0.0
        val board = WipeBoard(
            tag, play.context.wipeValue.wipeDelta(play.game, tag, play.cardId), play.context.wipeValue.wipeImpact(play.cardId, play.game),
            play.context.wipeValue.wipeChainCost(play.cardId), play.opponent.creatures.size, play.player.creatures.size,
            play.catalog.type == CardType.ACTION
        )
        return WipeJudge.penalty(board, play.settings.wipes)
    }

    /** Epic Quest: its Omni forges a key once 7 Sanctum cards were played, which this hand can still do this turn. */
    private fun omniReachable(play: PlayContext): Boolean {
        if (!play.settings.wipes.omniConditionGuard) return false
        if (play.settings.keys.epicQuestEarly && play.context.epicQuest.startable(play.player)) return true
        val condition = (play.context.traits.omniEffect(play.cardId) as? Conditional)?.condition as? CardsOfHousePlayedThisTurn ?: return false
        val playedAlready = play.player.cardsPlayedThisTurnByHouse[condition.house] ?: 0
        val inHand = play.player.hand.count { play.player.effectiveHouseOf(it) == condition.house }
        return playedAlready + inHand >= condition.amount
    }

    private fun wasteNote(play: PlayContext, penalty: Double): String {
        val impact = play.context.wipeValue.wipeImpact(play.cardId, play.game)
        val hits = impact?.let { ", hitsEnemy=${format(it.first)} hitsOwn=${format(it.second)}" }.orEmpty()
        val board = "wipe[creatures own=${play.player.creatures.size} enemy=${play.opponent.creatures.size}$hits]"
        return if (penalty > 0) "$board, wipeWaste=${format(penalty)}" else board
    }
}
