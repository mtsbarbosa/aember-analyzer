package com.aember.analyzer.ai

import com.aember.analyzer.domain.ai.SituationalTag
import com.aember.analyzer.domain.ai.settings.CoreWeights
import com.aember.analyzer.domain.ai.settings.KeyRaceSettings
import com.aember.analyzer.domain.ai.settings.WipeSettings
import com.aember.analyzer.domain.ai.tactical.CardTraits
import com.aember.analyzer.domain.ai.tactical.ScoringFormulas
import com.aember.analyzer.domain.ai.tactical.WipeBoard
import com.aember.analyzer.domain.ai.tactical.WipeJudge
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ScoringFormulasTest {

    @Test
    fun `forge urgency peaks just below a key`() {
        val core = CoreWeights()
        assertThat(listOf(3, 4, 5, 6).map { ScoringFormulas.forgeUrgency(it, core) })
            .containsExactly(0.0, core.secondKeyUrgencyBonus, core.forgeUrgencyBonus, 0.0)
    }

    @Test
    fun `halving is penalised without a swing and rewarded with one`() {
        val keys = KeyRaceSettings()
        assertThat(ScoringFormulas.halvingAdjust(2, 2, keys)).isPositive()
        assertThat(ScoringFormulas.halvingAdjust(10, 0, keys)).isNegative()
    }

    @Test
    fun `placement takes the flank beside the protector`() {
        assertThat(ScoringFormulas.preferredPlacement(listOf(0), 3)).isEqualTo(0)
        assertThat(ScoringFormulas.preferredPlacement(listOf(2), 3)).isEqualTo(3)
        assertThat(ScoringFormulas.preferredPlacement(listOf(0, 1), 2)).isEqualTo(0)
    }

    @Test
    fun `a full wipe that pays is rewarded, one into a single creature is not`() {
        val wipes = WipeSettings()
        fun board(delta: Double, enemies: Int) =
            WipeBoard(SituationalTag.WIPE_FULL, delta, delta to 0.0, 1.2, enemies, 0, isAction = true)
        assertThat(WipeJudge.penalty(board(3.0, 3), wipes)).isNegative()
        assertThat(WipeJudge.penalty(board(3.0, 1), wipes)).isEqualTo(1.0)
    }

    @Test
    fun `steal all but N is not counted as a plain amber denial`() {
        assertThat(CardTraits.symbolAmberDenial("play: steal 1<a>.")).isTrue()
        assertThat(CardTraits.symbolAmberDenial("play: steal all but 6 of your opponent's <a>.")).isFalse()
    }
}
