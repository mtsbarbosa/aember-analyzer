package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of `test/server/cards/03-WC` for the Logos cards (batch B6). */
class WcLogosTest {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    @Test
    fun `edai edie archives a card and taxes the opponent's keys per archived card`() {
        val s = scenario { player1 { house(House.LOGOS); hand("edai-edie-4x4", "punch"); archives("troll", "krump") }; player2 { } }
        s.play("edai-edie-4x4")
        assertThat(s.p1.archives).hasSize(3)
        s.chooseHouse(House.LOGOS)
        assertThat(ForgeRules.keyCost(com.aember.analyzer.engine.support.CoreCardLibrary.create(), s.game, s.p2)).isEqualTo(9)
    }

    @Test
    fun `tautau vapors draws 2 and archives 1`() {
        val s = scenario { player1 { house(House.LOGOS); hand("tautau-vapors"); deck(*filler) }; player2 { } }
        s.play("tautau-vapors")
        assertThat(s.p1.hand).hasSize(1)
        assertThat(s.p1.archives).hasSize(1)
    }

    @Test
    fun `information exchange steals 2 after the opponent stole from us`() {
        val s = scenario { player1 { house(House.LOGOS); hand("information-exchange", "information-exchange") }; player2 { amber(5) } }
        s.play("information-exchange")
        assertThat(s.p1.amber).isEqualTo(1)
        s.p2.stoleAmberThisTurn = true
        s.play("information-exchange")
        assertThat(s.p1.amber).isEqualTo(3)
    }

    @Test
    fun `babbling bibliophile draws 2 on reap`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("babbling-bibliophile"); deck(*filler) }; player2 { } }
        s.reap("babbling-bibliophile")
        assertThat(s.p1.hand).hasSize(2)
    }

    @Test
    fun `wormhole technician plays a Logos top card and archives other cards`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("wormhole-technician"); deck("troll", *filler) }; player2 { } }
        s.reap("wormhole-technician")
        assertThat(s.p1.archives).containsExactly("troll")
    }

    @Test
    fun `titan guardian draws 2 when destroyed off a flank`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("dust-pixie"); inPlay("titan-guardian"); inPlay("dust-pixie"); deck(*filler) }; player2 { house(House.BROBNAR); inPlay("troll") } }
        s.p1.creature("titan-guardian").damage = 4
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.fight("troll", "titan-guardian")
        assertThat(s.p1.hand.size).isGreaterThanOrEqualTo(2)
    }

    @Test
    fun `code monkey archives its neighbors and gains 2 when they share a house`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("dextre"); inPlay("dextre"); hand("code-monkey") }; player2 { } }
        s.play("code-monkey", flank = 1)
        assertThat(s.p1.board()).containsExactly("code-monkey")
        assertThat(s.p1.archives).hasSize(2)
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `daughter refills the hand to 7`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("daughter"); deck(*filler) }; player2 { } }
        s.endTurn()
        assertThat(s.p1.hand).hasSize(7)
    }

    @Test
    fun `zenzizenzizenzic refills 2 extra cards from the center`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("dust-pixie"); inPlay("zenzizenzizenzic"); inPlay("dust-pixie"); deck(*filler) }; player2 { } }
        s.endTurn()
        assertThat(s.p1.hand).hasSize(8)
    }

    @Test
    fun `thorium plasmate moves a creature next to its own house and damages it`() {
        val s = scenario { player1 { house(House.LOGOS); hand("thorium-plasmate") }; player2 { inPlay("troll"); inPlay("dextre"); inPlay("krump") } }
        s.play("thorium-plasmate")
        assertThat(s.p2.creatures.map { it.damage }.sum()).isEqualTo(2)
    }

    @Test
    fun `cndle unit draws after an enemy reap and captures on action`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("cndle-unit"); deck(*filler) }; player2 { house(House.BROBNAR); inPlay("troll"); amber(2) } }
        s.useAbility("cndle-unit", "Capture 1A")
        assertThat(s.p1.creature("cndle-unit").capturedAmber).isEqualTo(1)
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        val before = s.p1.hand.size
        s.reap("troll")
        assertThat(s.p1.hand).hasSize(before + 1)
    }

    @Test
    fun `data forge forges at plus 10 reduced by the cards in hand`() {
        val s = scenario { player1 { house(House.LOGOS); hand("data-forge", "punch", "punch", "punch", "punch") }; player2 { } }
        s.p1.amber = 12
        s.play("data-forge")
        assertThat(s.p1.keys).isEqualTo(1)
    }

    @Test
    fun `groupthink tank hits creatures that share a house with a neighbor`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("groupthink-tank") }; player2 { inPlay("troll"); inPlay("krump"); inPlay("dextre") } }
        s.useAbility("groupthink-tank", "Deal 4D to each creature that shares a house with at least 1 of its neighbors")
        assertThat(s.p2.creature("dextre").damage).isEqualTo(0)
        assertThat(s.p2.creature("troll").damage).isEqualTo(4)
        assertThat(s.p2.creature("krump").damage).isEqualTo(4)
    }

    @Test
    fun `reassembling automaton heals and moves to a flank instead of dying`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("reassembling-automaton"); inPlay("dust-pixie") }; player2 { house(House.BROBNAR); inPlay("troll") } }
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.fight("troll", "reassembling-automaton")
        val auto = s.p1.creature("reassembling-automaton")
        assertThat(auto.damage).isEqualTo(0)
        assertThat(auto.exhausted).isTrue()
    }

    @Test
    fun `self bolstering automata gets two counters when it was ready and damaged`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("self-bolstering-automata"); inPlay("dust-pixie") }; player2 { house(House.BROBNAR); inPlay("troll") } }
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.fight("troll", "self-bolstering-automata")
        val auto = s.p1.creature("self-bolstering-automata")
        assertThat(auto.power).isEqualTo(3)
        assertThat(auto.damage).isEqualTo(0)
    }

    @Test
    fun `dr milli archives a card per extra enemy creature`() {
        val s = scenario { player1 { house(House.LOGOS); hand("dr-milli", "punch", "krump", "troll") }; player2 { inPlay("dextre"); inPlay("troll"); inPlay("krump") } }
        s.play("dr-milli")
        assertThat(s.p1.archives).hasSize(3)
    }

    @Test
    fun `hyde and velum archive each other from the discard pile`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("hyde"); discard("velum"); deck(*filler) }; player2 { house(House.BROBNAR); inPlay("troll") } }
        s.p1.creature("hyde").damage = 3
        s.endTurn()
        s.fight("troll", "hyde")
        assertThat(s.p1.archives).containsExactlyInAnyOrder("velum", "hyde")
    }

    @Test
    fun `mini groupthink tank deals 8 to a creature sharing a house with both neighbors`() {
        val s = scenario { player1 { house(House.LOGOS); hand("mini-groupthink-tank") }; player2 { inPlay("troll"); inPlay("krump"); inPlay("ganger-chieftain") } }
        s.play("mini-groupthink-tank")
        assertThat(s.p2.board()).doesNotContain("krump")
    }

    @Test
    fun `universal keylock raises key costs and is destroyed when a key is forged`() {
        val s = scenario { player1 { house(House.LOGOS); artifact("universal-keylock") }; player2 { } }
        s.chooseHouse(House.LOGOS)
        assertThat(ForgeRules.keyCost(com.aember.analyzer.engine.support.CoreCardLibrary.create(), s.game, s.p1)).isEqualTo(9)
        assertThat(ForgeRules.keyCost(com.aember.analyzer.engine.support.CoreCardLibrary.create(), s.game, s.p2)).isEqualTo(9)
    }

    @Test
    fun `universal recycle bin archives a purged card`() {
        val s = scenario { player1 { house(House.LOGOS); artifact("universal-recycle-bin"); purged("troll") }; player2 { } }
        s.useAbility("universal-recycle-bin", "Archive a purged card you own")
        assertThat(s.p1.archives).containsExactly("troll")
    }

    @Test
    fun `academy training makes the creature a Logos creature with a reap draw`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("troll"); hand("academy-training"); deck(*filler) }; player2 { } }
        s.play("academy-training", target = s.p1.creature("troll").instanceId)
        assertThat(s.p1.creature("troll").house).isEqualTo(House.LOGOS)
        s.reap("troll")
        assertThat(s.p1.hand).hasSize(1)
    }

    @Test
    fun `discombobulator protects the amber of its host's controller`() {
        val s = scenario { player1 { house(House.LOGOS); inPlay("troll"); hand("discombobulator"); amber(3) }; player2 { hand("punch") } }
        s.play("discombobulator", target = s.p1.creature("troll").instanceId)
        assertThat(s.p1.amberCannotBeStolen).isTrue()
    }
}
