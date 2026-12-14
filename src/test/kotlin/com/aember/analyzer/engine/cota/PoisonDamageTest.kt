package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Poison destroys only the creature that actually takes the fight damage (keyteki `ApplyDamageAction`). */
class PoisonDamageTest {

    private fun board(armor: Int? = null, shadow: Boolean = false): Scenario = scenario {
        player1 { house(House.UNTAMED); inPlay("macis-asp") }
        player2 {
            house(House.DIS)
            inPlay("troll", armor = armor)
            if (shadow) inPlay("shadow-self")
        }
    }

    private fun Scenario.survivors() = p2.creatures.map { it.cardId }

    @Test
    fun `poison does nothing when armor absorbs all the damage`() {
        val s = board(armor = 5)
        s.fight("macis-asp", "troll")
        assertThat(s.survivors()).containsExactly("troll")
    }

    @Test
    fun `poison does nothing through a ward, which is used up`() {
        val s = board()
        s.p2.creatures.single().ward = true
        s.fight("macis-asp", "troll")
        assertThat(s.survivors()).containsExactly("troll")
        assertThat(s.p2.creatures.single().ward).isFalse()
    }

    @Test
    fun `poison follows redirected damage to the creature that takes it`() {
        val s = board(shadow = true)
        s.fight("macis-asp", "troll")
        assertThat(s.survivors()).containsExactly("troll")
    }

    @Test
    fun `poison still destroys a damaged survivor`() {
        val s = board()
        s.fight("macis-asp", "troll")
        assertThat(s.survivors()).isEmpty()
    }
}
