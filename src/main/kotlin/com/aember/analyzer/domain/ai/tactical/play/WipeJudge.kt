package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.ai.SituationalTag
import com.aember.analyzer.domain.ai.settings.WipeSettings

/** The board as a wipe of [tag] sees it. [impact] is (enemy worth lost, own worth lost), null when unknown. */
data class WipeBoard(
    val tag: SituationalTag,
    val delta: Double,
    val impact: Pair<Double, Double>?,
    val chainCost: Double,
    val enemyCreatures: Int,
    val ownCreatures: Int,
    val isAction: Boolean
)

/** Waste avoidance (Phase 6a): what playing a wipe on this board costs (negative: a bonus). */
object WipeJudge {

    /** The base play value of an artifact (see `CardPlayValuation`). */
    private const val ARTIFACT_EFFECT_VALUE = 0.8

    fun penalty(board: WipeBoard, wipes: WipeSettings): Double {
        val full = board.tag == SituationalTag.WIPE_FULL
        val unworthy = isUnworthy(board, wipes)
        // A wipe that pays for itself earns a bonus scaling with the net worth it removes,
        // so a lost board is wiped before filler plays (and before own creatures enter).
        val net = if (full) board.delta else board.impact?.let { it.first - it.second } ?: 0.0
        val favor = if (!unworthy && net > 0.0) minOf(wipes.wipeFavorCap, net * wipes.wipeFavorBonus) else 0.0
        val loss = if (full && wipes.wipeByCount && !unworthy) 0.0 else maxOf(0.0, -board.delta)
        // An artifact's only value here is its effect (Epic Quest: archive our Knights, a dud Omni): it is worth a discard, not a play.
        val effectValue = if (board.isAction) 1.0 else if (wipes.archiveOwnGuard) ARTIFACT_EFFECT_VALUE else 0.0
        return loss + waste(board, wipes) + (if (unworthy) effectValue else 0.0) - favor
    }

    /** Soft (filtered) wipes are played readily: the pure-waste constant applies when there is nothing to hit. */
    private fun waste(board: WipeBoard, wipes: WipeSettings): Double = when {
        board.tag == SituationalTag.WIPE_FULL -> if (board.enemyCreatures == 0) wipes.wipeWastePenalty else 0.0
        board.impact?.first?.let { it <= 0.0 } == true -> wipes.wipeWastePenalty * 0.5
        else -> 0.0
    }

    /**
     * A wipe that does not pay for itself has no effect value. A full wipe must net more than its chain cost;
     * a soft wipe must take out more enemy worth than own worth.
     */
    private fun isUnworthy(board: WipeBoard, wipes: WipeSettings): Boolean {
        if (board.tag != SituationalTag.WIPE_FULL) {
            val floor = if (wipes.wipeChainAware) board.chainCost else 0.0
            return board.impact != null && board.impact.first - board.impact.second <= floor
        }
        if (!wipes.wipeByCount) {
            return board.delta <= (if (wipes.wipeChainAware) board.chainCost else wipes.wipeFullMinDelta)
        }
        // Human Gateway plays (Torsen vs Ingrid logs): never into fewer than 2 enemy creatures, readily into
        // even-sized boards (own 5 vs enemy 4, 4 vs 3).
        if (board.enemyCreatures < wipes.wipeFullMinEnemy) return true
        if (wipes.wipeChainAware) return board.delta <= board.chainCost
        return board.delta <= wipes.wipeFullMinDelta && board.enemyCreatures + wipes.wipeCountSlack < board.ownCreatures
    }
}
