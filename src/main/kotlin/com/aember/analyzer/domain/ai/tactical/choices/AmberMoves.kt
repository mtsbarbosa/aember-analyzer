package com.aember.analyzer.domain.ai.tactical.choices

import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState

/**
 * Moving 1 amber from a creature to another (Chant of Hubris). Amber on a creature goes to its controller's opponent
 * when it leaves play, so ours should sit on their creatures: the weakest, which we can kill.
 */
class AmberMoves(private val context: AiContext) {
    fun choose(player: PlayerState, purpose: String, candidates: List<InPlayCard>): InPlayCard? {
        val worth = context.creatureValue::creatureWorth
        val (ours, theirs) = candidates.partition { it.controllerIndex == player.index }
        return when (purpose) {
            "chant-of-hubris-from" ->
                ours.filter { it.capturedAmber > 0 }
                    .takeIf { theirs.isNotEmpty() }
                    ?.minByOrNull(worth)
                    ?: theirs.filter { it.capturedAmber > 0 }
                             .takeIf { theirs.size > 1 }
                             ?.maxByOrNull(worth)
            // The source is the one creature not offered; of ours the amber goes to theirs, of theirs to a weaker one.
            "chant-of-hubris-to" ->
                theirs.minByOrNull(worth)
                      ?: ours.maxByOrNull(worth)
            else -> null
        }
    }
}
