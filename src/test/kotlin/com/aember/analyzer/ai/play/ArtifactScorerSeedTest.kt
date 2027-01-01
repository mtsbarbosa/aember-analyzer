package com.aember.analyzer.ai.play

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.domain.ai.tactical.use.ArtifactScorer
import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.ai.tactical.valuation.ReturnValuation
import com.aember.analyzer.domain.engine.action.UseArtifactAction
import com.aember.analyzer.domain.model.House
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class ArtifactScorerSeedTest {

    private val context = context()
    private val cardValue = CardPlayValuation(context, AriseValuation(context))
    private val artifacts = ArtifactScorer(context, cardValue, ReturnValuation(context, cardValue))
    private val weight = context.settings.core.actionAbilityWeight

    private fun seed(vararg discard: String): Double {
        val s = board(House.SHADOWS, me = { artifact("nepenthe-seed"); discard(*discard) })
        s.p2.amber = 9
        return artifacts.score(s.game, UseArtifactAction(s.p1.artifacts.single().instanceId, "omni")).score
    }

    @Test
    fun `the seed is left alone on a dull discard`() {
        assertThat(seed()).isCloseTo((1.0 - 1.2) * weight, within(1e-9))
        assertThat(seed("too-much-to-protect")).isGreaterThan(weight)
    }
}
