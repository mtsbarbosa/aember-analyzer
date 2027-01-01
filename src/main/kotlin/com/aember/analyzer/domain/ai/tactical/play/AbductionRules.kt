package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.model.countCard
import com.aember.analyzer.domain.ai.tactical.valuation.AbductionCombo.Companion.ABDUCTION
import com.aember.analyzer.domain.ai.tactical.valuation.AbductionCombo.Companion.GENEROSITY
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House

/** The order of a turn in a deck built on Martian Generosity and Key Abduction. */
internal object AbductionRules {

    private const val HELD = -10.0
    private const val SET_UP = 2.0
    /** Above ending the turn, below the reaps that add to the draw. */
    private const val AFTER_REAPS = 0.2

    /** Generosity goes first when it makes the Abductions forge, after the reaps that feed it. */
    val generosityFirst = PlayRule { play ->
        if (play.cardId != GENEROSITY || !setsUp(play)) return@PlayRule null
        val reapsLeft = play.player.creatures.any { !it.exhausted && !it.stun && it.house == House.MARS }
        if (reapsLeft) Adjustment(AFTER_REAPS - play.base, "generosityAfterReaps")
        else Adjustment(SET_UP, "generositySetsUpAbduction")
    }

    val abductionWaitsForGenerosity = PlayRule { play ->
        if (play.cardId != ABDUCTION || !setsUp(play)) null else Adjustment(HELD, "waitsForGenerosity")
    }

    /** Actions, artifacts and upgrades wait: each one played first is one card less off the forge. */
    val keepsHandForAbduction = PlayRule { play ->
        val combo = play.context.abduction
        val waits = play.cardId != ABDUCTION && play.cardId != GENEROSITY && play.catalog.type != CardType.CREATURE &&
            combo.active(play.player) && combo.ready(play.game, play.player)
        if (!waits) null else Adjustment(HELD, "keepsHandForAbduction")
    }

    /**
     * Generosity makes a forge possible that the Abductions in hand would not get without it: none forges now, or
     * there are two, and it pays for the second.
     */
    private fun setsUp(play: PlayContext): Boolean {
        val combo = play.context.abduction
        return !(!combo.active(play.player)
                || !combo.generosityForges(play.game, play.player))
                && (!combo.forgesNow(play.game, play.player) || play.player.hand.countCard(ABDUCTION) > 1)
    }
}
