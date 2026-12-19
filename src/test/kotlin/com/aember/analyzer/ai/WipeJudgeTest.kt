package com.aember.analyzer.ai

import com.aember.analyzer.domain.ai.SituationalTag
import com.aember.analyzer.domain.ai.settings.WipeSettings
import com.aember.analyzer.domain.ai.tactical.play.WipeBoard
import com.aember.analyzer.domain.ai.tactical.play.WipeJudge
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

/** The penalty is what playing the wipe costs; negative is a bonus. An unworthy action loses its 1.0 effect value. */
class WipeJudgeTest {

    private val wipes = WipeSettings()

    private fun full(
        delta: Double, enemies: Int = 3, own: Int = 0, chain: Double = 1.2, isAction: Boolean = true
    ) = WipeBoard(SituationalTag.WIPE_FULL, delta, null, chain, enemies, own, isAction)

    private fun soft(impact: Pair<Double, Double>?, delta: Double, chain: Double = 0.0) =
        WipeBoard(SituationalTag.WIPE_SOFT, delta, impact, chain, 3, 3, isAction = true)

    private fun assertPenalty(board: WipeBoard, expected: Double, settings: WipeSettings = wipes) {
        assertThat(WipeJudge.penalty(board, settings)).isCloseTo(expected, within(1e-9))
    }

    @Test
    fun `a full wipe that pays earns a bonus up to the cap`() {
        assertPenalty(full(3.0), -3.0 * wipes.wipeFavorBonus)
        assertPenalty(full(10.0), -wipes.wipeFavorCap)
    }

    @Test
    fun `a full wipe needs enough enemy creatures`() {
        assertPenalty(full(3.0, enemies = 1), 1.0)
        // An artifact loses its base value instead (Epic Quest), unless the guard is off.
        assertPenalty(full(3.0, enemies = 1, isAction = false), 0.8)
        assertPenalty(full(3.0, enemies = 1, isAction = false), 0.0, wipes.copy(archiveOwnGuard = false))
    }

    @Test
    fun `a full wipe must beat its chain cost`() {
        assertPenalty(full(1.0, chain = 1.2), 1.0)
    }

    @Test
    fun `wiping an empty enemy board costs the loss, the waste and the effect`() {
        assertPenalty(full(-2.0, enemies = 0, own = 2), 2.0 + wipes.wipeWastePenalty + 1.0)
    }

    @Test
    fun `without chain awareness an even board may still be wiped`() {
        val byCount = wipes.copy(wipeChainAware = false)
        assertPenalty(full(0.0, enemies = 4, own = 5), 0.0, byCount)
        assertPenalty(full(0.0, enemies = 4, own = 6), 1.0, byCount)
    }

    @Test
    fun `by worth alone a full wipe must net the minimum delta`() {
        val byWorth = wipes.copy(wipeChainAware = false, wipeByCount = false)
        assertPenalty(full(0.2), 1.0, byWorth)
        assertPenalty(full(0.5), -0.5 * wipes.wipeFavorBonus, byWorth)
    }

    @Test
    fun `a soft wipe that takes more than it costs is favoured`() {
        assertPenalty(soft(3.0 to 1.0, delta = 2.0), -2.0 * wipes.wipeFavorBonus)
    }

    @Test
    fun `a soft wipe with nothing to hit is half a waste`() {
        assertPenalty(soft(0.0 to 0.0, delta = 0.0), wipes.wipeWastePenalty * 0.5 + 1.0)
    }

    @Test
    fun `a soft wipe that mostly hits our own board costs the difference`() {
        assertPenalty(soft(1.0 to 3.0, delta = -2.0), 2.0 + 1.0)
    }

    @Test
    fun `a soft chain wipe must beat its chains too`() {
        assertPenalty(soft(2.0 to 1.5, delta = 0.5, chain = 0.8), 1.0)
    }

    @Test
    fun `a soft wipe with unknown victims only counts a loss`() {
        assertPenalty(soft(null, delta = -1.5), 1.5)
        assertPenalty(soft(null, delta = 1.5), 0.0)
    }
}
