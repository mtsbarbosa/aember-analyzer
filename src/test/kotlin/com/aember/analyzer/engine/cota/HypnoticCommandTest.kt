package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** "For each friendly Mars creature, choose an enemy creature to capture 1A": the same creature may be chosen again, as in keyteki. */
class HypnoticCommandTest {

    private fun played(amber: Int, mars: Int, enemies: PlayerSpec.() -> Unit): Scenario {
        val s = scenario {
            player1 {
                house(House.MARS)
                hand("hypnotic-command")
                repeat(mars) { inPlay("zorg") }
            }
            player2 {
                amber(amber)
                enemies()
            }
        }
        s.play("hypnotic-command")
        return s
    }

    @Test
    fun `a lone enemy creature captures once per Mars creature`() {
        val s = played(amber = 4, mars = 3) { inPlay("troll") }
        assertThat(s.p2.creatures.single().capturedAmber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `it stops when the opponent runs out of amber`() {
        val s = played(amber = 2, mars = 3) { inPlay("troll") }
        assertThat(s.p2.creatures.single().capturedAmber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(0)
    }

    @Test
    fun `every capture lands when there are fewer enemy creatures than Mars creatures`() {
        val s = played(amber = 6, mars = 3) { inPlay("troll"); inPlay("krump") }
        assertThat(s.p2.creatures.sumOf { it.capturedAmber }).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `every capture goes on the enemy creature that is easiest to kill`() {
        val s = scenario {
            player1 {
                house(House.MARS)
                hand("hypnotic-command")
                repeat(3) { inPlay("zorg") }
            }
            player2 {
                amber(6)
                inPlay("troll")
                inPlay("dust-imp")
            }
        }
        s.play("hypnotic-command")
        assertThat(s.p2.creatures.first { it.cardId == "dust-imp" }.capturedAmber).isEqualTo(3)
        assertThat(s.p2.creatures.first { it.cardId == "troll" }.capturedAmber).isEqualTo(0)
    }

    @Test
    fun `nothing happens without an enemy creature`() {
        val s = played(amber = 4, mars = 3) { }
        assertThat(s.p2.amber).isEqualTo(4)
    }
}
