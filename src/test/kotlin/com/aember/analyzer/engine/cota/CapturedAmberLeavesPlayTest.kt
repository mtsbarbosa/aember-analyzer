package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * Amber captured on a creature goes to the opponent of its controller when the creature leaves play
 * (keyteki Card.onLeavesPlay). It used to vanish.
 */
class CapturedAmberLeavesPlayTest {

    @Test
    fun `a wipe gives the amber captured on enemy creatures back to us`() {
        val s = scenario {
            player1 { house(House.DIS); hand("gateway-to-dis"); amber(1) }
            player2 { house(House.BROBNAR); inPlay("krump", capturedAmber = 3); inPlay("firespitter", capturedAmber = 2) }
        }
        s.run {
            play("gateway-to-dis")
            assertThat(p2.creatures).isEmpty()
            assertThat(p1.amber).isEqualTo(6)
            assertThat(p2.amber).isEqualTo(0)
        }
    }

    @Test
    fun `our own creature with captured amber leaving play pays the opponent`() {
        val s2 = scenario {
            player1 { house(House.DIS); hand("gateway-to-dis"); inPlay("pit-demon", capturedAmber = 2) }
            player2 { house(House.BROBNAR) }
        }
        s2.run {
            play("gateway-to-dis")
            assertThat(p2.amber).isEqualTo(2)
            assertThat(p1.amber).isEqualTo(0)
        }
    }

    @Test
    fun `a returned creature releases its amber too`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("nature-s-call") }
            player2 { house(House.BROBNAR); inPlay("krump", capturedAmber = 4) }
        }
        s.run {
            play("nature-s-call")
            assertThat(p2.hand).contains("krump")
            assertThat(p1.amber).isEqualTo(4 + 1) // 4 released + Nature's Call amber icon
        }
    }
}
