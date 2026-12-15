package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ControlTheWeakTest {
    @Test
    fun `forces the house where the opponent has the least to use`() {
        val s = scenario {
            player1 { house(House.DIS); hand("control-the-weak") }
            player2 { inPlay("dodger"); inPlay("noddy-the-thief"); inPlay("troll") }
        }
        s.run {
            play("control-the-weak")
            assertThat(p2.forcedHouseNextTurn).isEqualTo(House.BROBNAR)
            assertThat(p2.deniedHousesNextTurn).isEmpty()
        }
    }

    @Test
    fun `a stunned creature does not count as a reaper when picking the forced house`() {
        val s = scenario {
            player1 { house(House.DIS); hand("control-the-weak") }
            player2 { inPlay("dodger", stunned = true); inPlay("noddy-the-thief", stunned = true); inPlay("troll"); inPlay("bumpsy") }
        }
        s.run {
            play("control-the-weak")
            assertThat(p2.forcedHouseNextTurn).isEqualTo(House.SHADOWS)
        }
    }

    @Test
    fun `the opponent can only choose the forced house next turn`() {
        val s = scenario {
            player1 { house(House.DIS); hand("control-the-weak") }
            player2 { inPlay("dodger"); inPlay("troll") }
        }
        s.run {
            play("control-the-weak")
            val forced = p2.forcedHouseNextTurn!!
            endTurn()
            assertThat(com.aember.analyzer.domain.engine.action.ActionGenerator(com.aember.analyzer.engine.support.CoreCardLibrary.create()).generate(game).filterIsInstance<com.aember.analyzer.domain.engine.action.ChooseHouseAction>().map { it.house })
                .containsExactly(forced)
        }
    }
}

/** Lash of Broken Dreams: "Keys cost +3A during your opponent's next turn" covers key cheats too. */
class LashKeyCheatTest {
    private fun lashed(): com.aember.analyzer.engine.support.Scenario {
        val s = scenario {
            player1 { house(House.DIS); artifact("lash-of-broken-dreams") }
            player2 { house(House.UNTAMED); hand("key-charge") }
        }
        return s
    }

    @Test
    fun `key charge cannot forge at 7 amber under Lash`() {
        lashed().run {
            useAbility("lash-of-broken-dreams", "action")
            endTurn()
            p2.amber = 8
            chooseHouse(House.UNTAMED)
            play("key-charge")
            assertThat(p2.keys).isEqualTo(0)
        }
    }

    @Test
    fun `key charge forges at 10 amber under Lash`() {
        lashed().run {
            useAbility("lash-of-broken-dreams", "action")
            endTurn()
            p2.amber = 10
            chooseHouse(House.UNTAMED)
            play("key-charge")
            assertThat(p2.keys).isEqualTo(1)
        }
    }
}
