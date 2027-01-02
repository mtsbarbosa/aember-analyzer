package com.aember.analyzer.ai.play

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.ai.valuation.library
import com.aember.analyzer.domain.ai.tactical.play.CreaturePlacement
import com.aember.analyzer.domain.ai.tactical.play.NeighborCombo
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

/** [CreaturePlacement] and [NeighborCombo]: which flank or position a creature takes. */
class PlacementTest {

    private val combat = context().settings.combat

    private fun card(id: String) = library.cardData(id)!!

    private fun line(house: House = House.BROBNAR, me: PlayerSpec.() -> Unit) = board(house, me)

    private fun Scenario.place(id: String, at: Int, overrides: String = "") =
        CreaturePlacement.score(context(overrides), PlayCardAction(id, placementIndex = at), card(id), p1)

    @Test
    fun `only creatures are placed`() {
        assertThat(line { inPlay("troll") }.place("punch", 0)).isZero()
    }

    @Test
    fun `a protector goes beside the creature that needs it`() {
        val s = line { inPlay("troll", capturedAmber = 2); inPlay("dust-imp") }

        assertThat(s.place("challe-the-safeguard", 0) - s.place("challe-the-safeguard", 2))
            .isCloseTo(combat.protectorPlacementBonus, within(1e-9))
    }

    @Test
    fun `an off-flank engine is covered`() {
        val s = line { inPlay("titan-librarian"); inPlay("dust-imp") }
        val off = "protectorPlacement=false"

        assertThat(s.place("troll", 0, off) - s.place("troll", 2, off))
            .isCloseTo(combat.offFlankCoverBonus, within(1e-9))
    }

    @Test
    fun `a creature that wants the center is moved toward it`() {
        val s = line { inPlay("captain-val-jericho"); inPlay("dust-imp") }
        val off = "protectorPlacement=false"

        assertThat(s.place("troll", 0, off) - s.place("troll", 2, off))
            .isCloseTo(combat.centerPlacementBonus, within(1e-9))
    }

    @Test
    fun `a Deploy creature that wants neighbors takes two over one`() {
        val s = line { inPlay("dust-imp"); inPlay("dust-imp") }
        val off = "protectorPlacement=false"

        assertThat(s.place("lion-bautrem", 1, off)).isCloseTo(2 * combat.deployNeighborBonus, within(1e-9))
        assertThat(s.place("weasand", 1, off)).isCloseTo(combat.deployCenterBonus, within(1e-9))
        assertThat(s.place("weasand", 0, off)).isLessThan(0.0)
    }

    @Test
    fun `readying a neighbor is worth what it could not otherwise do`() {
        val s = line {
            inPlay("troll"); inPlay("troll", exhausted = true); inPlay("dust-imp", exhausted = true)
            inPlay("troll", exhausted = true, stunned = true); inPlay("drummernaut", exhausted = true)
        }
        val worth = s.p1.creatures.map { NeighborCombo.readyWorth(context(), s.p1, card("ganger-chieftain"), it) }

        // ready, exhausted, off-house, stunned, loop partner
        listOf(0.0, 1.0, 0.3, 0.0, 3.0).zip(worth).forEach { (expected, actual) ->
            assertThat(actual).isCloseTo(expected, within(1e-9))
        }
    }

    @Test
    fun `Ganger Chieftain takes the flank of its loop partner`() {
        val s = line { inPlay("troll"); inPlay("drummernaut", exhausted = true) }
        fun score(at: Int) = NeighborCombo.score(
            context(), PlayCardAction("ganger-chieftain", placementIndex = at), card("ganger-chieftain"), s.p1
        )

        assertThat(score(2)).isGreaterThan(score(0))
    }

    @Test
    fun `the loop partner is not buried behind another creature`() {
        val s = line { inPlay("drummernaut"); inPlay("troll"); hand("ganger-chieftain") }
        fun score(at: Int) =
            NeighborCombo.score(context(), PlayCardAction("dust-imp", placementIndex = at), card("dust-imp"), s.p1)

        assertThat(score(0)).isEqualTo(-combat.neighborPlacementWeight)
        assertThat(score(2)).isZero()
    }

    @Test
    fun `a loop needs a Giant beside a creature that returns Giants`() {
        val s = line { inPlay("drummernaut"); inPlay("troll") }
        val (drummernaut, troll) = s.p1.creatures

        assertThat(NeighborCombo.loops(context(), card("ganger-chieftain"), drummernaut)).isTrue()
        assertThat(NeighborCombo.loops(context(), card("ganger-chieftain"), troll)).isFalse()
        assertThat(NeighborCombo.loops(context(), card("dust-imp"), drummernaut)).isFalse()
    }
}
