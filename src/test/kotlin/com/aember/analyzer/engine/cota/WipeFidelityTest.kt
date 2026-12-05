package com.aember.analyzer.engine.cota

import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Wipe cards whose filters the generator used to drop (each was "destroy every creature"). */
class WipeFidelityTest {

    private val library = CoreCardLibrary.create()
    private fun houseOf(id: String) = library.cardData(id)!!.house

    @Test
    fun `Save the Pack destroys only damaged creatures and gains a chain`() {
        val s = scenario {
            player1 { house(houseOf("save-the-pack")); hand("save-the-pack"); inPlay("troll", damage = 1); inPlay("bumpsy") }
            player2 { inPlay("krump", damage = 2); inPlay("tunk") }
        }
        s.run { play("save-the-pack") }
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("bumpsy")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("tunk")
        assertThat(s.p1.chains).isEqualTo(1)
    }

    @Test
    fun `Coward's End destroys only undamaged creatures`() {
        val s = scenario {
            player1 { house(houseOf("coward-s-end")); hand("coward-s-end"); inPlay("troll", damage = 1) }
            player2 { inPlay("krump", damage = 2); inPlay("tunk") }
        }
        s.run { play("coward-s-end") }
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("troll")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("krump")
        assertThat(s.p1.chains).isEqualTo(3)
    }

    @Test
    fun `The Spirit's Way spares creatures with power below 3`() {
        val s = scenario {
            player1 { house(houseOf("the-spirit-s-way")); hand("the-spirit-s-way"); inPlay("dust-imp", power = 2) }
            player2 { inPlay("troll"); inPlay("dew-faerie", power = 2) }
        }
        s.run { play("the-spirit-s-way") }
        assertThat(s.p1.creatures).hasSize(1)
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("dew-faerie")
    }

    @Test
    fun `Perilous Wild destroys only elusive creatures`() {
        val s = scenario {
            player1 { house(houseOf("perilous-wild")); hand("perilous-wild"); inPlay("dew-faerie") }
            player2 { inPlay("urchin"); inPlay("troll") }
        }
        s.run { play("perilous-wild") }
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("troll")
    }

    @Test
    fun `Guilty Hearts destroys only creatures holding amber`() {
        val s = scenario {
            player1 { house(houseOf("guilty-hearts")); hand("guilty-hearts"); inPlay("dust-imp") }
            player2 { inPlay("troll", capturedAmber = 1); inPlay("tunk") }
        }
        s.run { play("guilty-hearts") }
        assertThat(s.p1.creatures).hasSize(1)
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("tunk")
    }

    @Test
    fun `Hecatomb destroys Dis creatures and each player gains amber per own destroyed`() {
        val s = scenario {
            player1 { house(houseOf("hecatomb")); hand("hecatomb"); inPlay("dust-imp"); inPlay("troll"); amber(0) }
            player2 { inPlay("ember-imp"); inPlay("shooler"); inPlay("tunk"); amber(0) }
        }
        s.run { play("hecatomb") }
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("troll")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("tunk")
        assertThat(s.p2.amber).isEqualTo(2)
        assertThat(s.p1.amber).isGreaterThanOrEqualTo(1)
    }

    @Test
    fun `Champion's Challenge leaves only the strongest creature on each side`() {
        val s = scenario {
            player1 { house(houseOf("champion-s-challenge")); hand("champion-s-challenge"); inPlay("troll"); inPlay("dust-imp", power = 2) }
            player2 { inPlay("krump"); inPlay("tunk", power = 1); inPlay("dew-faerie", power = 2) }
        }
        s.run { play("champion-s-challenge") }
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("troll")
        assertThat(s.p2.creatures).hasSize(1)
    }

    @Test
    fun `Begone destroys Dis creatures when that favors us and gains amber otherwise`() {
        val good = scenario {
            player1 { house(houseOf("begone")); hand("begone"); amber(0) }
            player2 { inPlay("ember-imp"); inPlay("tunk") }
        }
        good.run { play("begone") }
        assertThat(good.p2.creatures.map { it.cardId }).containsExactly("tunk")
        assertThat(good.p1.amber).isEqualTo(0)

        val bad = scenario {
            player1 { house(houseOf("begone")); hand("begone"); inPlay("dust-imp"); amber(0) }
            player2 { inPlay("tunk") }
        }
        bad.run { play("begone") }
        assertThat(bad.p1.creatures).hasSize(1)
        assertThat(bad.p1.amber).isGreaterThanOrEqualTo(1)
    }

    @Test
    fun `The Common Cold deals 1 to all and destroys Mars creatures only when favorable`() {
        val s = scenario {
            player1 { house(houseOf("the-common-cold")); hand("the-common-cold"); inPlay("troll") }
            player2 { inPlay("tunk"); inPlay("krump") }
        }
        s.run { play("the-common-cold") }
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("krump")
        assertThat(s.p2.creatures.single().damage).isEqualTo(1)
        assertThat(s.p1.creatures.single().damage).isEqualTo(1)
    }

    @Test
    fun `Piranha Monkeys do not damage themselves`() {
        val s = scenario {
            player1 { house(houseOf("piranha-monkeys")); hand("piranha-monkeys"); inPlay("troll") }
            player2 { inPlay("krump") }
        }
        s.run { play("piranha-monkeys") }
        assertThat(s.p1.creatures.first { it.cardId == "piranha-monkeys" }.damage).isEqualTo(0)
        assertThat(s.p2.creatures.single().damage).isEqualTo(2)
    }
}
