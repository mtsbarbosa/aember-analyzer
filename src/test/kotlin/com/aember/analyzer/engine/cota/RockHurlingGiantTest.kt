package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki RockhurlingGiant.spec.js, plus the "may": any creature can be picked, and the default never turns it on our own. */
class RockHurlingGiantTest {

    private fun giantAndValdr(house: House, vararg hand: String) = scenario {
        player1 { house(house); inPlay("rock-hurling-giant"); hand(*hand) }
        player2 { inPlay("valdr"); hand("mind-barb") }
    }

    @Test
    fun `discarding Brobnar cards from hand throws rocks`() {
        val s = giantAndValdr(House.BROBNAR, "troll", "loot-the-bodies")
        s.discard("troll")
        assertThat(s.p2.creatures.single().damage).isEqualTo(4)
        s.discard("loot-the-bodies")
        assertThat(s.p2.creatures).isEmpty()
    }

    @Test
    fun `a discard made by a card effect counts`() {
        val s = giantAndValdr(House.LOGOS, "troll", "loot-the-bodies", "sloppy-labwork")
        s.play("sloppy-labwork")
        assertThat(s.p2.creatures.single().damage).isEqualTo(4)
    }

    @Test
    fun `it does not trigger on the opponent's turn`() {
        val s = giantAndValdr(House.LOGOS, "troll")
        s.endTurn()
        s.chooseHouse(House.DIS)
        s.play("mind-barb")
        assertThat(s.p1.discard).contains("troll")
        assertThat(s.p2.creatures.single().damage).isZero()
    }

    @Test
    fun `with no enemy creature the rock is not thrown at our own`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("rock-hurling-giant"); hand("troll") } }
        s.discard("troll")
        assertThat(s.p1.creatures.single().damage).isZero()
    }

    @Test
    fun `the player may throw the rock at their own creature`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("rock-hurling-giant"); hand("troll") } }
        s.game.damageTargetChooser = { _, options, _, _ -> options.single() }
        s.discard("troll")
        assertThat(s.p1.creatures.single().damage).isEqualTo(4)
    }

    @Test
    fun `the tactical AI declines rather than hit its own creature`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("rock-hurling-giant"); hand("troll") } }
        val ai = TacticalAI(CoreCardLibrary.create(), AISettings())
        s.game.damageTargetChooser = { p, options, amount, optional -> ai.chooseDamageTarget(s.game, p, options, amount, optional) }
        s.discard("troll")
        assertThat(s.p1.creatures.single().damage).isZero()
    }
}
