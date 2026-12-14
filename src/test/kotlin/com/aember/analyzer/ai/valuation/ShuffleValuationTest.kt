package com.aember.analyzer.ai.valuation

import com.aember.analyzer.domain.ai.tactical.valuation.ShuffleValuation
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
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

    private fun adjust(me: PlayerSpec.() -> Unit, opponent: PlayerSpec.() -> Unit): Double {
        val s = board(House.BROBNAR, me, opponent)
        return shuffle.adjust(s.game, s.p1, s.p2).first
    }

    @Test
    fun `shuffling a big enemy board from an empty one is worth up to the cap`() {
        assertThat(adjust(me = {}) { repeat(2) { inPlay("troll") } }).isEqualTo(picks.shuffleCap)
    }

    @Test
    fun `having to shuffle our own good creatures costs`() {
        assertThat(adjust(me = { repeat(2) { inPlay("troll") } }) {}).isNegative()
    }

    @Test
    fun `playing now scores lower while a cheaper creature in hand could be shuffled instead`() {
        fun boardWith(vararg hand: String) = adjust(me = { inPlay("troll"); inPlay("troll"); hand(*hand) }) {
            repeat(2) { inPlay("troll") }
        }
        assertThat(boardWith("bumpsy")).isLessThan(boardWith())
    }
}
