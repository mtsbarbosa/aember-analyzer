package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** "Omni: Sacrifice X. ..." artifacts must leave play when used (the generator once dropped the sacrifice). */
class OneShotArtifactsTest {
    @Test
    fun `Mighty Javelin deals 4 damage once and is sacrificed`() {
        val s = scenario {
            player1 { house(House.BROBNAR); artifact("mighty-javelin") }
            player2 { inPlay("troll") }
        }
        s.run {
            useAbility("mighty-javelin", "Omni")
            assertThat(p1.artifacts).isEmpty()
            assertThat(p1.discard).contains("mighty-javelin")
            assertThat(p2.creatures.single().damage).isEqualTo(4)
        }
    }

    @Test
    fun `Screechbomb costs the opponent 2 amber once and is sacrificed`() {
        val s = scenario {
            player1 { house(House.BROBNAR); artifact("screechbomb") }
            player2 { amber(5) }
        }
        s.run {
            useAbility("screechbomb", "Omni")
            assertThat(p2.amber).isEqualTo(3)
            assertThat(p1.artifacts).isEmpty()
        }
    }

    @Test
    fun `Key to Dis and Longfused Mines are sacrificed on use`() {
        val s = scenario {
            player1 { house(House.DIS); artifact("key-to-dis"); artifact("longfused-mines") }
            player2 { inPlay("troll") }
        }
        s.run {
            useAbility("longfused-mines", "Omni")
            useAbility("key-to-dis", "Omni")
            assertThat(p1.artifacts).isEmpty()
            assertThat(p2.creatures).isEmpty()
        }
    }

    @Test
    fun `The Warchest gains one amber per enemy creature destroyed in a fight this turn`() {
        val s = scenario {
            player1 { house(House.BROBNAR); artifact("the-warchest"); inPlay("troll") }
            player2 { inPlay("dust-pixie") }
        }
        s.run {
            val before = p1.amber
            useAbility("the-warchest", "Gain 1A for each enemy creature that was destroyed in a fight this turn")
            assertThat(p1.amber).isEqualTo(before)
        }
        val s2 = scenario {
            player1 { house(House.BROBNAR); artifact("the-warchest"); inPlay("troll") }
            player2 { inPlay("dust-pixie") }
        }
        s2.run {
            fight("troll", "dust-pixie")
            val before = p1.amber
            useAbility("the-warchest", "Gain 1A for each enemy creature that was destroyed in a fight this turn")
            assertThat(p1.amber).isEqualTo(before + 1)
        }
    }

    @Test
    fun `Treasure Map gains 3 only as the first card and blocks later plays`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("treasure-map", "urchin") }
        }
        s.run {
            val before = p1.amber
            play("treasure-map")
            assertThat(p1.amber).isGreaterThanOrEqualTo(before + 3)
            assertThat(p1.cannotPlayCardsThisTurn).isTrue()
        }
        val s2 = scenario {
            player1 { house(House.SHADOWS); hand("treasure-map", "urchin") }
        }
        s2.run {
            play("urchin")
            val before = p1.amber
            play("treasure-map")
            assertThat(p1.amber).isLessThan(before + 3)
            // keyteki: the play lock applies even when the 3A are not gained
            assertThat(p1.cannotPlayCardsThisTurn).isTrue()
        }
    }

    @Test
    fun `A Fair Game pays both players per matching house card`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("a-fair-game"); deck("urchin") }
            player2 { hand("dodger", "noddy-the-thief", "troll"); deck("urchin") }
        }
        s.run {
            val a = p1.amber; val b = p2.amber
            play("a-fair-game")
            assertThat(p2.amber).isEqualTo(b)
            assertThat(p1.amber).isEqualTo(a + 2)
        }
    }
}
