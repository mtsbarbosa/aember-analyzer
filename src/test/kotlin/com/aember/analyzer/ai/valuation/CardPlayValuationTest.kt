package com.aember.analyzer.ai.valuation

import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class CardPlayValuationTest {

    private val context = context()
    private val arise = AriseValuation(context)
    private val cards = CardPlayValuation(context, arise)
    private val picks = context.settings.picks

    private fun pips(id: String) = library.cardData(id)!!.amber.toDouble()

    private fun Scenario.value(id: String, asCopy: Boolean = false) = cards.value(id, game, p1, asCopy)

    private fun at(house: House, amber: Int = 0, opponentAmber: Int = 0): Scenario =
        board(house, me = { hand("urchin") }).also { it.p1.amber = amber; it.p2.amber = opponentAmber }

    @Test
    fun `a card off the active house is worth less, unless it is copied`() {
        val home = at(House.SHADOWS).value("urchin")
        assertThat(home).isCloseTo(arise.replayValue("urchin"), within(1e-9))
        assertThat(at(House.DIS).value("urchin")).isCloseTo(home * picks.pickOffHouseFactor, within(1e-9))
        assertThat(at(House.DIS).value("urchin", asCopy = true)).isCloseTo(home, within(1e-9))
    }

    @Test
    fun `a steal is worth only what the opponent has`() {
        val empty = at(House.SHADOWS).value("nerve-blast")
        val stocked = at(House.SHADOWS, opponentAmber = 3).value("nerve-blast")
        assertThat(stocked - pips("nerve-blast")).isCloseTo(1.0, within(1e-9))
        assertThat(empty).isLessThan(stocked)
    }

    @Test
    fun `a key cheat is worth most when it forges now`() {
        fun cheat(amber: Int) = at(House.UNTAMED, amber = amber).value("key-charge") - pips("key-charge")
        assertThat(cheat(7)).isEqualTo(6.0 + pips("key-charge"))
        assertThat(cheat(4)).isEqualTo(1.0)
        assertThat(cheat(1)).isCloseTo(0.2, within(1e-9))
    }

    @Test
    fun `mimicry waits while the opponent has nothing worth copying`() {
        fun mimicry(opponentAmber: Int, vararg discard: String): Double {
            val s = board(House.UNTAMED, me = { hand("mimicry") }) { discard(*discard) }
            s.p2.amber = opponentAmber
            return cards.mimicryAdjust(s.game, s.p1).first
        }
        assertThat(mimicry(0)).isEqualTo(-1.5)
        assertThat(mimicry(0, "nerve-blast")).isNegative()
        assertThat(mimicry(9, "too-much-to-protect")).isPositive()
    }

    @Test
    fun `the seed is left alone on a dull discard`() {
        fun seed(vararg discard: String): Double {
            val s = board(House.SHADOWS, me = { discard(*discard) })
            s.p2.amber = 9
            return cards.seedAdjust(s.game, s.p1).first
        }
        assertThat(seed()).isEqualTo(-1.2)
        assertThat(seed("too-much-to-protect")).isPositive()
    }
}
