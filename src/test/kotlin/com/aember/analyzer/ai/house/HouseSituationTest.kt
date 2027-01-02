package com.aember.analyzer.ai.house

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.ai.valuation.library
import com.aember.analyzer.domain.ai.tactical.house.HouseSituation
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class HouseSituationTest {

    private val house = context().settings.house

    private fun at(me: PlayerSpec.() -> Unit = {}, opponent: PlayerSpec.() -> Unit = {}) =
        board(me = me, opponent = opponent)

    /** Amber is set after the setup, whose forge step would spend it. */
    private fun Scenario.amber(mine: Int = 0, theirs: Int = 0) = apply { p1.amber = mine; p2.amber = theirs }

    private fun Scenario.read(of: House, overrides: String = "") = HouseSituation(context(overrides)).read(game, of)

    /** What the term switched off by [off] adds. */
    private fun Scenario.term(of: House, off: String) = read(of).first - read(of, off).first

    @Test
    fun `switched off, the board adds nothing`() {
        val s = at({ inPlay("troll") }).amber(mine = 5)

        assertThat(s.read(House.BROBNAR, "houseSituational=false")).isEqualTo(0.0 to "")
    }

    @Test
    fun `ready reapers count for more the closer they bring the key`() {
        val reapers: PlayerSpec.() -> Unit = { inPlay("troll"); inPlay("troll") }
        val far = at(reapers).amber(mine = 3).read(House.BROBNAR)
        val reaching = at(reapers).amber(mine = 4).read(House.BROBNAR)

        assertThat(far.first).isCloseTo(2 * house.houseAmberWeight * 3 / 6, within(1e-9))
        assertThat(reaching.first).isCloseTo(2 * house.houseAmberWeight * 4 / 6 + house.houseKeyBonus, within(1e-9))
        assertThat(reaching.second).contains("key+")
    }

    @Test
    fun `reaching the third key is worth more`() {
        val s = at({ inPlay("troll"); inPlay("troll") }).amber(mine = 4)
        s.p1.keys = 2

        assertThat(s.term(House.BROBNAR, "houseWinningKeyBonus=0")).isCloseTo(house.houseWinningKeyBonus, within(1e-9))
    }

    @Test
    fun `exhausted and stunned creatures bring no amber`() {
        val s = at({ inPlay("troll", exhausted = true); inPlay("troll", stunned = true) }).amber(mine = 4)

        assertThat(s.read(House.BROBNAR).second).doesNotContain("key+")
    }

    @Test
    fun `a steal counts in full against a key threat and half against a lead`() {
        val hand: PlayerSpec.() -> Unit = { hand("urchin") }

        assertThat(at(hand).amber(theirs = 4).read(House.SHADOWS).first).isCloseTo(house.houseDenialBonus, within(1e-9))
        assertThat(at(hand).amber(theirs = 3).read(House.SHADOWS).first)
            .isCloseTo(house.houseDenialBonus * 0.5, within(1e-9))
        assertThat(at(hand).amber(theirs = 1).read(House.SHADOWS).second).doesNotContain("deny+")
    }

    @Test
    fun `steal all but N is worth what it would take, up to a cap`() {
        val hand: PlayerSpec.() -> Unit = { hand("too-much-to-protect") }
        val small = at(hand).amber(theirs = 9)
        val huge = at(hand).amber(theirs = 30)

        assertThat(small.term(House.SHADOWS, "houseStealAware=false"))
            .isCloseTo(3 * house.houseStealWeight, within(1e-9))
        assertThat(huge.term(House.SHADOWS, "houseStealAware=false")).isCloseTo(house.houseStealCap, within(1e-9))
        assertThat(at(hand).amber(theirs = 6).read(House.SHADOWS).second).doesNotContain("steal+")
    }

    @Test
    fun `removal counts when their board outweighs ours, up to a cap`() {
        val one = at({ hand("punch") }) { inPlay("troll") }
        val many = at({ hand("punch") }) { repeat(6) { inPlay("troll") } }
        val even = at({ hand("punch"); inPlay("troll") }) { inPlay("troll") }

        assertThat(one.read(House.BROBNAR).first).isBetween(1e-9, house.houseThreatCap - 1e-9)
        assertThat(many.read(House.BROBNAR).first).isCloseTo(house.houseThreatCap, within(1e-9))
        assertThat(even.read(House.BROBNAR).second).doesNotContain("threat+")
    }

    @Test
    fun `a steal with nothing to take is a dead card`() {
        val s = at({ hand("nerve-blast") })

        val (value, notes) = s.read(House.SHADOWS)

        assertThat(value).isNegative()
        assertThat(notes).contains("dead-")
    }

    @Test
    fun `The Sting is chosen to get rid of it when a key can be paid`() {
        val s = at({ artifact("the-sting") }).amber(mine = 6)

        assertThat(s.term(House.SHADOWS, "houseForgeSkipBonus=0")).isCloseTo(house.houseForgeSkipBonus, within(1e-9))
        assertThat(s.amber(mine = 5).read(House.SHADOWS).second).doesNotContain("freeForge")
    }

    @Test
    fun `a charging key artifact weighs more with every counter`() {
        val of = library.cardData("redacted")!!.house
        val s = at({ artifact("redacted") })
        assertThat(s.term(of, "houseChargeKeyWeight=0")).isCloseTo(house.houseChargeKeyWeight, within(1e-9))

        s.p1.artifacts.single().capturedAmber = 2
        assertThat(s.term(of, "houseChargeKeyWeight=0")).isCloseTo(3 * house.houseChargeKeyWeight, within(1e-9))
    }

    @Test
    fun `a harmful upgrade counts for its house on their creature and against it on ours`() {
        val of = library.cardData("painmail")!!.house
        fun worn(target: PlayerSpec.() -> Unit, opponent: PlayerSpec.() -> Unit) =
            at({ hand("painmail"); target() }, opponent).also { s ->
                val troll = (s.p1.creatures + s.p2.creatures).single()
                s.play("painmail", target = troll.instanceId)
            }

        val theirs = worn({}) { inPlay("troll") }
        val ours = worn({ inPlay("troll") }) {}

        assertThat(theirs.term(of, "houseHarmUpgradeWeight=0")).isPositive()
        assertThat(ours.term(of, "houseHarmUpgradeWeight=0")).isNegative()
    }
}
