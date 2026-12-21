package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.ai.tactical.format

/** Play rules for Worlds Collide cards whose text has a cliff the base score cannot see. */
internal object WcRules {
    const val CRASSOSAURUS = "crassosaurus"

    /** Crassosaurus is purged, and its captured amber goes to the opponent, unless it captures the full 10. */
    val crassosaurus = PlayRule { play ->
        if (!play.settings.cards.crassosaurusGate || play.cardId != CRASSOSAURUS) return@PlayRule null
        val reach = minOf(play.opponent.amber, 10) + play.player.amber
        if (reach >= 10) return@PlayRule null
        val penalty = play.settings.cards.crassosaurusPenalty
        Adjustment(-penalty, "crassosaurus cannot reach 10 (${reach}) -${format(penalty)}", wastesCard = true)
    }
}
