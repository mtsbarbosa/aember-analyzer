package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Card behaviour checked against keyteki's implementations and specs (`test/server/cards/02-AoA`). */
class AoaCardAuditTest {

    @Test
    fun `skullion's sacrifice resolves the victim's destroyed ability`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("brend-the-fanatic"); hand("skullion") }
            player2 { house(House.DIS); amber(3) }
        }
        s.play("skullion")
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isZero()
    }

    @Test
    fun `life for a life destroys its victim`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("brend-the-fanatic"); hand("life-for-a-life") }
            player2 { house(House.DIS); inPlay("troll"); amber(3) }
        }
        s.play("life-for-a-life")
        assertThat(s.p1.amber).isEqualTo(4) // 3 stolen by Brend's "Destroyed:" plus the card's amber icon
        assertThat(s.p2.creatures).allMatch { it.damage == 6 }
    }

    // Neffru.spec: "should cause the owner of a destroyed creature to gain an amber when Neffru attacks and kills it"
    @Test
    fun `neffru gives the owner an amber`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("neffru") }
            player2 { house(House.LOGOS); inPlay("helper-bot"); amber(3) }
        }
        s.fight("neffru", "helper-bot")
        assertThat(s.p2.amber).isEqualTo(4)
    }

    // Neffru.spec: "should not cause anyone to gain an amber when Neffru attacks and they both die"
    @Test
    fun `neffru gives nothing when it dies in the same fight`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("neffru") }
            player2 { house(House.LOGOS); inPlay("dysania"); amber(3) }
        }
        s.fight("neffru", "dysania")
        assertThat(s.p1.creatures + s.p2.creatures).isEmpty()
        assertThat(s.p1.amber).isZero()
        assertThat(s.p2.amber).isEqualTo(3)
    }

    // Soulkeeper.spec: "should let the player choose between the untagged most-powerful creatures"
    @Test
    fun `soulkeeper skips a creature that is already dying`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("old-yurk") }
            player2 { house(House.BROBNAR); inPlay("bilgum-avalanche", damage = 1); inPlay("yantzee-gang") }
        }
        val yurk = s.p1.creatures.single()
        s.p1.hand.add("soulkeeper")
        s.play("soulkeeper", target = yurk.instanceId, house = House.DIS)
        s.fight("old-yurk", "bilgum-avalanche")
        assertThat(s.p2.creatures).isEmpty()
    }

    @Test
    fun `might makes right sacrifices 25 power to forge a key`() {
        val s = scenario {
            player1 { house(House.BROBNAR); repeat(4) { inPlay("troll") }; hand("might-makes-right") }
            player2 { house(House.DIS) }
        }
        s.play("might-makes-right")
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.creatures).isEmpty()
    }

    @Test
    fun `might makes right keeps its creatures when forging is forbidden`() {
        val s = scenario {
            player1 { house(House.BROBNAR); repeat(4) { inPlay("troll") }; hand("might-makes-right") }
            player2 { house(House.DIS); inPlay("bronze-key-imp") }
        }
        s.play("might-makes-right")
        assertThat(s.p1.keys).isZero()
        assertThat(s.p1.creatures).hasSize(4)
    }
}
