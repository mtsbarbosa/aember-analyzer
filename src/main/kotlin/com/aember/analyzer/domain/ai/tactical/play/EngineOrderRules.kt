package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.ai.tactical.effectiveHouseOf
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.CardType

/** Creature engines that depend on what stands beside them or on the creature count when they act. */
internal object EngineOrderRules {

    val rule = PlayRule { play ->
        val combat = play.settings.combat
        if (play.catalog.type != CardType.CREATURE) return@PlayRule null
        val player = play.player
        val house = player.effectiveHouseOf(play.cardId)
        var bonus = 0.0
        val notes = mutableListOf<String>()

        // Titan Librarian is played first: the creatures played after it cover its flank.
        if (combat.offFlankEngine && CardTag.OFF_FLANK_ENGINE in play.catalog.tags) {
            val covers = player.hand.count { id ->
                id != play.cardId && player.effectiveHouseOf(id) == player.activeHouse &&
                    play.context.library.cardData(id)?.type == CardType.CREATURE
            }.coerceAtMost(2)
            if (covers > 0) { bonus += covers * combat.offFlankFirstBonus; notes += "offFlankFirst[$covers covers]" }
        }

        // Professor Sutterkin draws per friendly creature of its house: creatures of the house go down before it reaps.
        if (combat.reapDrawOrder && house != null) {
            val ready = player.creatures.count { c ->
                !c.exhausted && !c.stun && c.house == house &&
                    play.context.library.cardData(c.cardId)?.tags?.contains(CardTag.REAP_DRAW_PER_CREATURE) == true
            }
            if (ready > 0 && player.activeHouse == house) {
                val gain = minOf(combat.reapDrawCap, ready * combat.reapDrawBonus)
                bonus += gain; notes += "beforeDrawReap[$ready ready]"
            }
        }
        if (bonus == 0.0) null else Adjustment(bonus, notes.joinToString(", "))
    }
}
