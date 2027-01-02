package com.aember.analyzer.ai.valuation

import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.ai.tactical.valuation.PurgeValuation
import com.aember.analyzer.domain.ai.tactical.valuation.ReturnValuation
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class PurgeAndReturnValuationTest {

    private val context = context()
    private val purge = context.purge
    private val returns =
        ReturnValuation(context, CardPlayValuation(context, AriseValuation(context)))

    private fun Scenario.infurnace(valuation: PurgeValuation = purge) = valuation.infurnace(game, p1)

    @Test
    fun `a creature with more to it is a bigger threat`() {
        assertThat(purge.threat("troll")).isGreaterThan(purge.threat("dust-imp"))
        assertThat(purge.threat("punch")).isZero()
        assertThat(purge.threat("no-such-card")).isZero()
    }

    @Test
    fun `against a key threat the biggest bonus icons of theirs go`() {
        val s = board(me = {}) { discard("troll", "punch#aa", "punch") }
        s.p2.amber = 6

        val (theirs, cards) = s.infurnace()!!

        assertThat(theirs).isTrue()
        assertThat(cards.first()).isEqualTo("punch#aa")
        assertThat(cards).hasSize(2)
    }

    @Test
    fun `with little amber to drain, or both switches off, the card's default stands`() {
        val poor = board(me = {}) { discard("punch") }
        val off = context("infurnaceDangerPick=false,infurnaceMidPick=false").purge
        val rich = board(me = {}) { discard("punch") }
        rich.p2.amber = 6

        assertThat(poor.infurnace()).isNull()
        assertThat(rich.infurnace(off)).isNull()
    }

    @Test
    fun `nothing to return from no candidates`() {
        val s = board(me = {})

        assertThat(returns.best(s.game, s.p1, emptyList())).isNull()
    }

    @Test
    fun `amber on the creature counts against returning it`() {
        val s = board(House.SHADOWS, me = { inPlay("urchin", capturedAmber = 3); inPlay("urchin") })
        s.p2.amber = 5

        assertThat(returns.best(s.game, s.p1, s.p1.creatures)!!.first.capturedAmber).isZero()
    }

    @Test
    fun `a steal to repeat is worth more with amber to take`() {
        fun value(opponentAmber: Int): Double {
            val s = board(House.SHADOWS, me = { inPlay("urchin") })
            s.p2.amber = opponentAmber
            return returns.best(s.game, s.p1, s.p1.creatures)!!.second
        }

        assertThat(value(5)).isGreaterThan(value(0))
    }

    @Test
    fun `a creature that cannot be replayed this turn only loses its body`() {
        val s = board(House.SHADOWS, me = { inPlay("troll") })

        assertThat(returns.best(s.game, s.p1, s.p1.creatures)!!.second).isNegative()
    }
}
