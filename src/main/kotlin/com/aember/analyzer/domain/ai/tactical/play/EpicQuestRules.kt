package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.ai.tactical.effectiveHouseOf
import com.aember.analyzer.domain.ai.tactical.valuation.EpicQuestPlan

/** The Epic Quest plan: the artifact goes down early, and on the big turn every goal-house card is played. */
internal object EpicQuestRules {

    val rule = PlayRule { play ->
        val quest = play.context.epicQuest
        val keys = play.settings.keys
        val goal = quest.goal
        when {
            goal == null || !quest.active(play.player) -> null
            // Played early: it enters exhausted, so it cannot forge the turn it comes down.
            play.cardId == EpicQuestPlan.CARD ->
                if (keys.epicQuestEarly && !quest.usable(play.player) && quest.startable(play.player)) Adjustment(keys.epicQuestPlayBonus, "epicQuestEarly") else null
            !keys.epicQuestFinish || !quest.usable(play.player) -> null
            play.player.effectiveHouseOf(play.cardId) != goal.house -> null
            quest.playedThisTurn(play.player) >= goal.amount -> null
            !quest.reachableFromHand(play.player) -> null
            else -> Adjustment(
                keys.epicQuestPlayBonus,
                "epicQuestCount[${quest.playedThisTurn(play.player)}/${goal.amount}, hand ${quest.inHand(play.player)}]"
            )
        }
    }
}
