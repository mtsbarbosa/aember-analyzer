package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of the Star Alliance blasters (`_BlasterCard`). */
class WcBlasterTest {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }

    @Test
    fun `kirby's blaster draws 2 when played on Com Officer Kirby and not on others`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("kirby-s-blaster"); inPlay("com-officer-kirby"); deck("punch", "troll", "krump", "punch") }; player2 { } }
        s.play("kirby-s-blaster", target = s.p1.creature("com-officer-kirby").instanceId)
        assertThat(s.p1.hand).hasSize(2)
        val other = scenario { player1 { house(House.STAR_ALLIANCE); hand("kirby-s-blaster"); inPlay("lamindra"); deck("punch", "troll", "krump", "punch") }; player2 { } }
        other.play("kirby-s-blaster", target = other.p1.creature("lamindra").instanceId)
        assertThat(other.p1.hand).isEmpty()
    }

    @Test
    fun `a blaster on another creature deals 2 damage on reap`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("molina-s-blaster"); inPlay("nurse-soto") }; player2 { inPlay("troll") } }
        s.play("molina-s-blaster", target = s.p1.creature("nurse-soto").instanceId)
        s.reap("nurse-soto")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
    }

    @Test
    fun `a blaster moves to its officer when one is in play, and pays its bonus`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("garcia-s-blaster"); inPlay("nurse-soto"); inPlay("sensor-chief-garcia") }
            player2 { amber(3); inPlay("troll") }
        }
        s.play("garcia-s-blaster", target = s.p1.creature("nurse-soto").instanceId)
        val before = s.p1.amber
        s.reap("nurse-soto")
        assertThat(s.p1.creature("sensor-chief-garcia").upgrades.map { it.cardId }).containsExactly("garcia-s-blaster")
        assertThat(s.p1.creature("nurse-soto").upgrades).isEmpty()
        assertThat(s.p1.amber).isEqualTo(before + 1 + 1)
    }

    @Test
    fun `khrkhar's blaster wards Khrkhar when attached to him`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("khrkhar-s-blaster"); inPlay("lieutenant-khrkhar") }; player2 { } }
        s.play("khrkhar-s-blaster", target = s.p1.creature("lieutenant-khrkhar").instanceId)
        assertThat(s.p1.creature("lieutenant-khrkhar").ward).isTrue()
    }

    @Test
    fun `molina's blaster deals 3 damage when attached to Molina`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("molina-s-blaster"); inPlay("armsmaster-molina") }; player2 { inPlay("troll") } }
        s.play("molina-s-blaster", target = s.p1.creature("armsmaster-molina").instanceId)
        assertThat(s.p2.creature("troll").damage).isEqualTo(3)
    }

    @Test
    fun `ingram's blaster fully heals a creature`() {
        val s = scenario { player1 { house(House.STAR_ALLIANCE); hand("ingram-s-blaster"); inPlay("medic-ingram"); inPlay("troll", damage = 6) }; player2 { } }
        s.play("ingram-s-blaster", target = s.p1.creature("medic-ingram").instanceId)
        assertThat(s.p1.creature("troll").damage).isZero()
    }
}
