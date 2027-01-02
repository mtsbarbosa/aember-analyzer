package com.aember.analyzer.ai.house

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.domain.ai.tactical.house.HouseScorer
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class HouseScorerTest {

    private val settings = context().settings
    private val core = settings.core
    private val house = settings.house

    private fun at(me: PlayerSpec.() -> Unit) = board(me = me)

    private fun Scenario.score(of: House, overrides: String = "") = HouseScorer(context(overrides)).score(game, of)

    /** The count of cards and creatures alone. */
    private fun Scenario.counted(of: House) = score(of, "houseSituational=false,houseKeyCheatBonus=0").score

    @Test
    fun `a house with nothing scores nothing`() {
        assertThat(at { hand("troll") }.counted(House.DIS)).isZero()
    }

    @Test
    fun `a creature in hand counts as a play and a share of one more`() {
        val s = at { hand("troll") }

        assertThat(s.counted(House.BROBNAR))
            .isCloseTo(core.playCardWeight * (1 + house.houseHandCreatureFactor), within(1e-9))
    }

    @Test
    fun `only ready creatures of the house count on the board`() {
        val ready = at { inPlay("troll") }
        val spent = at { inPlay("troll", exhausted = true); inPlay("troll", stunned = true) }

        assertThat(ready.counted(House.BROBNAR))
            .isCloseTo((core.reapWeight + core.fightWeight) * house.houseReadyCreatureFactor, within(1e-9))
        assertThat(spent.counted(House.BROBNAR)).isZero()
    }

    @Test
    fun `a house with plays but no creature is marked down`() {
        val s = at { hand("punch") }

        assertThat(s.counted(House.BROBNAR)).isCloseTo(core.playCardWeight - 0.25, within(1e-9))
    }

    @Test
    fun `a chain card spares the house that mark`() {
        val s = at { hand("library-access") }

        assertThat(s.counted(House.LOGOS)).isCloseTo(core.playCardWeight, within(1e-9))
    }

    @Test
    fun `a ready artifact counts, a support artifact does not`() {
        val support = at { artifact("hallowed-shield") }
        val spent = at { artifact("hallowed-shield", exhausted = true) }

        assertThat(support.counted(House.SANCTUM)).isZero()
        assertThat(support.score(House.SANCTUM, "houseSituational=false,houseSupportArtifacts=false").score)
            .isCloseTo(core.actionAbilityWeight * house.houseArtifactFactor, within(1e-9))
        assertThat(spent.score(House.SANCTUM, "houseSupportArtifacts=false").score).isZero()
    }

    @Test
    fun `a key cheat that forges now earns its house a bonus, from hand or archive`() {
        listOf<PlayerSpec.() -> Unit>({ hand("key-charge") }, { archives("key-charge") }).forEach { held ->
            val s = at(held)
            s.p1.amber = 7

            val score = s.score(House.UNTAMED)
            val without = s.score(House.UNTAMED, "houseKeyCheatBonus=0")

            assertThat(score.score - without.score).isCloseTo(house.houseKeyCheatBonus, within(1e-9))
            assertThat(score.situation).contains("keyCheatForge")
        }
    }

    @Test
    fun `a key cheat short of amber earns none`() {
        val s = at { hand("key-charge") }
        s.p1.amber = 3

        assertThat(s.score(House.UNTAMED).situation).doesNotContain("keyCheatForge")
    }

    @Test
    fun `a score never goes below zero`() {
        val s = at { hand("nerve-blast") }

        // A waste penalty far above what the card itself counts for.
        val score = s.score(House.SHADOWS, "oppAmberWasteAction=10")

        assertThat(score.house).isEqualTo(House.SHADOWS)
        assertThat(score.score).isZero()
        assertThat(score.situation).contains("dead-")
    }
}
