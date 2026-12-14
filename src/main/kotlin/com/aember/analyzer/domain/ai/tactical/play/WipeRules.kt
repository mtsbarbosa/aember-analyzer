package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.ai.SituationalTag
import com.aember.analyzer.domain.ai.tactical.WipeBoard
import com.aember.analyzer.domain.ai.tactical.WipeJudge
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.DamageComboPlanner
import com.aember.analyzer.domain.model.CardType

/** Board-wide effects: wipes, bounces and what feeds on them. */
internal class WipeRules(private val arise: AriseValuation, private val combo: DamageComboPlanner) {

    /** A bounce that releases captured amber or strips a capture engine. */
    val bounce = PlayRule { play ->
        if (!play.settings.wipes.bounceCaptured) return@PlayRule null
        val bonus = play.context.situational.bounceValue(play.cardId, play.game)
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
     * Waste avoidance (Phase 6a): wiping while our own board is worth more than the enemy's throws the card
     * away; into an empty enemy board it is a pure waste.
     */
    val waste = PlayRule { play ->
        val wipes = play.settings.wipes
        if (!wipes.situationalValuation) return@PlayRule null
        val situational = play.context.situational
        val tag = situational.tagFor(play.catalog) ?: return@PlayRule null
        val penalty = if (wipes.wipeWasteAvoidance) wastePenalty(play, tag) else 0.0
        Adjustment(-penalty, wasteNote(play, penalty), wastesCard = penalty > 0)
    }

    /** A spread source goes first, its payoff waits for it. */
    val damageCombo = PlayRule { play ->
        if (!play.settings.wipes.damagerCombo) return@PlayRule null
        combo.adjust(play.game, play.player, play.cardId)?.let { (adjust, note) ->
            Adjustment(adjust, "$note adj=${format(adjust)}")
        }
    }

    private fun wastePenalty(play: PlayContext, tag: SituationalTag): Double {
        val situational = play.context.situational
        val board = WipeBoard(
            tag, situational.wipeDelta(play.game, tag, play.cardId), situational.wipeImpact(play.cardId, play.game),
            situational.wipeChainCost(play.cardId), play.opponent.creatures.size, play.player.creatures.size,
            play.catalog.type == CardType.ACTION
        )
        return WipeJudge.penalty(board, play.settings.wipes)
    }

    private fun wasteNote(play: PlayContext, penalty: Double): String {
        val impact = play.context.situational.wipeImpact(play.cardId, play.game)
        val hits = impact?.let { ", hitsEnemy=${format(it.first)} hitsOwn=${format(it.second)}" }.orEmpty()
        val board = "wipe[creatures own=${play.player.creatures.size} enemy=${play.opponent.creatures.size}$hits]"
        return if (penalty > 0) "$board, wipeWaste=${format(penalty)}" else board
    }
}
