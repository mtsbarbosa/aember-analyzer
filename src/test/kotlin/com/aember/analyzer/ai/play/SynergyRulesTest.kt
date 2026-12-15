package com.aember.analyzer.ai.play

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.domain.ai.tactical.play.SynergyRules
import com.aember.analyzer.domain.ai.tactical.use.FightScorer
import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.ai.tactical.valuation.ShuffleValuation
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class SynergyRulesTest {

    private val context = context()
    private val rules = SynergyRules(
        FightScorer(context), CardPlayValuation(context, AriseValuation(context)), ShuffleValuation(context)
    )
    private val picks = context.settings.picks

    private fun shuffle(me: PlayerSpec.() -> Unit, opponent: PlayerSpec.() -> Unit): Double {
        val s = board(House.BROBNAR, me, opponent)
        return rules.shuffleAway.evaluate(s.weighing(context, "lost-in-the-woods"))!!.delta
    }

    @Test
    fun `shuffling a big enemy board from an empty one is worth up to the cap`() {
        assertThat(shuffle(me = {}) { repeat(2) { inPlay("troll") } }).isEqualTo(picks.shuffleCap)
    }

    @Test
    fun `having to shuffle our own good creatures costs`() {
        assertThat(shuffle(me = { repeat(2) { inPlay("troll") } }) {}).isNegative()
    }

    @Test
    fun `playing now scores lower while a cheaper creature in hand could be shuffled instead`() {
        fun boardWith(vararg hand: String) = shuffle(me = { inPlay("troll"); inPlay("troll"); hand(*hand) }) {
            repeat(2) { inPlay("troll") }
        }
        assertThat(boardWith("bumpsy")).isLessThan(boardWith())
    }

    @Test
    fun `mimicry waits while the opponent has nothing worth copying`() {
        fun mimicry(opponentAmber: Int, vararg discard: String): Double {
            val s = board(House.UNTAMED, me = { hand("mimicry") }) { discard(*discard) }
            s.p2.amber = opponentAmber
            return rules.mimicry.evaluate(s.weighing(context, "mimicry"))!!.delta
        }
        assertThat(mimicry(0)).isEqualTo(-1.5)
        assertThat(mimicry(0, "nerve-blast")).isNegative()
        assertThat(mimicry(9, "too-much-to-protect")).isPositive()
    }
}
