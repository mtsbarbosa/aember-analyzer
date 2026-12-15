package com.aember.analyzer.ai.valuation

import com.aember.analyzer.domain.ai.tactical.valuation.ShuffleValuation
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class ShuffleValuationTest {

    private val context = context()
    private val shuffle = ShuffleValuation(context)
    private val picks = context.settings.picks

    @Test
    fun `our creature with a play effect is cheaper to give up`() {
        val s = board(me = { inPlay("urchin"); inPlay("troll") })
        val (urchin, troll) = s.p1.creatures
        assertThat(shuffle.keepOwn(urchin)).isCloseTo(0.6 + 0.3 - picks.shuffleReplayValue, within(1e-9))
        assertThat(shuffle.keepOwn(troll)).isCloseTo(0.8 + 0.3, within(1e-9))
    }

    @Test
    fun `an enemy creature that would hurt us again is a worse pick`() {
        val s = board(me = {}) { inPlay("urchin"); inPlay("troll") }
        val (urchin, troll) = s.p2.creatures
        assertThat(shuffle.enemyScore(urchin)).isCloseTo(0.6 + 0.5 - picks.shuffleEnemyPlayHarm, within(1e-9))
        assertThat(shuffle.enemyScore(troll)).isCloseTo(0.8 + 0.5, within(1e-9))
    }
}
