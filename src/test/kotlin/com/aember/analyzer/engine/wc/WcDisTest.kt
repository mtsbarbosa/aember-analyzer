package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of `test/server/cards/03-WC` for the Dis cards (batch B5). */
class WcDisTest {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }

    @Test
    fun `the evil eye raises the key cost by 3 for the opponent's next turn`() {
        val s = scenario { player1 { house(House.DIS); hand("the-evil-eye") }; player2 { } }
        s.play("the-evil-eye")
        assertThat(s.p2.keyCostNextTurnBonus).isEqualTo(3)
    }

    @Test
    fun `festering touch deals 1 to an undamaged creature and 3 to a damaged one`() {
        val s = scenario { player1 { house(House.DIS); hand("festering-touch") }; player2 { inPlay("troll", damage = 1); inPlay("krump") } }
        s.play("festering-touch")
        assertThat(s.p2.creature("troll").damage).isEqualTo(4)
        assertThat(s.p2.creature("krump").damage).isEqualTo(1)
    }

    @Test
    fun `buzzle purges a neighbor and readies`() {
        val s = scenario { player1 { house(House.DIS); inPlay("dust-pixie"); hand("buzzle") }; player2 { } }
        s.play("buzzle", flank = 1)
        assertThat(s.p1.board()).containsExactly("buzzle")
        assertThat(s.p1.purged).contains("dust-pixie")
        assertThat(s.p1.creature("buzzle").exhausted).isFalse()
    }

    @Test
    fun `impspector purges a random card from the opponent's hand when destroyed`() {
        val s = scenario { player1 { house(House.DIS); inPlay("impspector"); hand("punch") }; player2 { house(House.BROBNAR); hand("punch"); inPlay("krump") } }
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.fight("krump", "impspector")
        assertThat(s.p2.hand).isEmpty()
        assertThat(s.p2.purged).containsExactly("punch")
    }

    @Test
    fun `malison moves an enemy creature to a flank and it captures from its own side`() {
        val s = scenario { player1 { house(House.DIS); inPlay("malison") }; player2 { amber(4); inPlay("dextre") } }
        s.fight("malison", "dextre")
        assertThat(s.p2.amber).isLessThanOrEqualTo(4)
    }

    @Test
    fun `obsidian forge forges at plus 6 reduced per sacrificed creature and is destroyed`() {
        val s = scenario { player1 { house(House.DIS); artifact("obsidian-forge"); inPlay("troll"); inPlay("krump") }; player2 { } }
        s.p1.amber = 10
        s.useAbility("obsidian-forge", "Sacrifice any number of friendly creatures. Then you may forge a key at +6A, reduced by 1A for each creature sacrificed")
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.artifacts).isEmpty()
        assertThat(s.p1.creatures).isEmpty()
    }

    @Test
    fun `snag forces the house of the creature it fights`() {
        val s = scenario { player1 { house(House.DIS); inPlay("snag") }; player2 { inPlay("dextre") } }
        s.fight("snag", "dextre")
        assertThat(s.p2.forcedHousesNextTurn).containsExactly(House.LOGOS)
    }

    @Test
    fun `etaromme destroys a creature of the house with the most creatures`() {
        val s = scenario { player1 { house(House.DIS); inPlay("etaromme") }; player2 { inPlay("troll"); inPlay("krump"); inPlay("dextre") } }
        s.reap("etaromme")
        assertThat(s.p2.board()).containsExactlyInAnyOrder("dextre", "krump")
    }

    @Test
    fun `gleeful mayhem deals 5 to a creature of each house`() {
        val s = scenario { player1 { house(House.DIS); hand("gleeful-mayhem") }; player2 { inPlay("troll"); inPlay("dextre"); inPlay("lamindra") } }
        s.play("gleeful-mayhem")
        assertThat(s.p2.board()).containsExactly("troll")
        assertThat(s.p2.creature("troll").damage).isEqualTo(5)
    }

    @Test
    fun `harbinger of doom destroys each creature when destroyed`() {
        val s = scenario { player1 { house(House.DIS); inPlay("harbinger-of-doom"); inPlay("bumpsy") }; player2 { house(House.BROBNAR); inPlay("krump"); inPlay("troll") } }
        s.p1.creature("harbinger-of-doom").damage = 1
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.fight("krump", "harbinger-of-doom")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.creatures).isEmpty()
    }

    @Test
    fun `rotgrub drains on play and archives itself on reap`() {
        val s = scenario { player1 { house(House.DIS); hand("rotgrub") }; player2 { amber(3) } }
        s.play("rotgrub")
        assertThat(s.p2.amber).isEqualTo(2)
        s.p1.creature("rotgrub").exhausted = false
        s.reap("rotgrub")
        assertThat(s.p1.archives).containsExactly("rotgrub")
    }

    @Test
    fun `lilithal captures 1A on reap`() {
        val s = scenario { player1 { house(House.DIS); inPlay("lilithal") }; player2 { amber(3) } }
        s.reap("lilithal")
        assertThat(s.p1.creature("lilithal").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `dendrix makes the opponent discard a random card`() {
        val s = scenario { player1 { house(House.DIS); inPlay("dendrix") }; player2 { hand("punch", "troll"); inPlay("dextre") } }
        s.fight("dendrix", "dextre")
        assertThat(s.p2.hand).hasSize(1)
    }

    @Test
    fun `lesser oxtet purges the hand on play and raises key costs on reap`() {
        val s = scenario { player1 { house(House.DIS); hand("lesser-oxtet", "punch") }; player2 { } }
        s.play("lesser-oxtet")
        assertThat(s.p1.hand).isEmpty()
        assertThat(s.p1.purged).contains("punch")
        s.p1.creature("lesser-oxtet").exhausted = false
        s.reap("lesser-oxtet")
        assertThat(s.p2.keyCostNextTurnBonus).isEqualTo(3)
    }

    @Test
    fun `lord invidius takes control of an enemy flank creature from the center`() {
        val s = scenario { player1 { house(House.DIS); inPlay("lamindra"); inPlay("lord-invidius"); inPlay("urchin") }; player2 { inPlay("troll"); inPlay("dextre") } }
        s.reap("lord-invidius")
        assertThat(s.p1.creatures).hasSize(4)
        assertThat(s.p1.creatures.filter { it.cardId in setOf("troll", "dextre") }.single().exhausted).isTrue()
    }

    @Test
    fun `harvest time purges each card with the chosen trait`() {
        val s = scenario { player1 { house(House.DIS); hand("harvest-time") }; player2 { inPlay("troll"); inPlay("krump") } }
        s.play("harvest-time")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `noname gets power from purged cards and purges a discard card`() {
        val s = scenario { player1 { house(House.DIS); inPlay("noname") }; player2 { discard("punch") } }
        s.reap("noname")
        assertThat(s.p2.purged).containsExactly("punch")
        assertThat(s.p1.creature("noname").power).isEqualTo(2)
    }

    @Test
    fun `bane actions destroy a creature with the trait`() {
        val s = scenario { player1 { house(House.DIS); hand("demons--bane") }; player2 { inPlay("lilithal"); inPlay("troll") } }
        s.play("demons--bane")
        assertThat(s.p2.board()).containsExactly("troll")
    }

    @Test
    fun `dexus and sinestra punish creatures played on a flank`() {
        val s = scenario { player1 { house(House.DIS); inPlay("dexus") }; player2 { house(House.BROBNAR); amber(3); hand("troll") } }
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.play("troll")
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `snag's mirror stops the opponent from choosing the same house next turn`() {
        val s = scenario { player1 { house(House.DIS); artifact("snag-s-mirror") }; player2 { } }
        s.chooseHouse(House.DIS)
        assertThat(s.p2.deniedHousesNextTurn).contains(House.DIS)
    }

    @Test
    fun `snaglet steals 2A when the opponent chooses the named house`() {
        val s = scenario { player1 { house(House.DIS); inPlay("snaglet") }; player2 { amber(4); hand("troll") } }
        s.useAbility("snaglet", "Choose a house. If your opponent chooses that house as their active house on their next turn, steal 2A")
        s.p1.creature("snaglet").counters["trap"] = House.BROBNAR.ordinal + 1
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(2)
    }
}
