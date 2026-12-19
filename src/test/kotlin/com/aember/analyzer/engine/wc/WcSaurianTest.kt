package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of `test/server/cards/03-WC` for the Saurian cards and exalt (batch B2). */
class WcSaurianTest {

    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }
    private fun Scenario.action(id: String) = useAbility(id, com.aember.analyzer.engine.support.CoreCardLibrary.create().scriptFor(id).actionAbilities().single())

    /** The other side's turn, then ours again in [house]; forging happens at the start of ours. */
    private fun Scenario.nextTurn(other: House, house: House) {
        endTurn(); chooseHouse(other); endTurn(); chooseHouse(house)
    }

    @Test
    fun `grimlocus dux exalts itself twice`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("grimlocus-dux") }; player2 { } }
        s.play("grimlocus-dux")
        assertThat(s.p1.creature("grimlocus-dux").capturedAmber).isEqualTo(2)
    }

    @Test
    fun `centurion stenopius gets 3 power per amber on it`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("centurion-stenopius") }; player2 { } }
        s.play("centurion-stenopius")
        val centurion = s.p1.creature("centurion-stenopius")
        assertThat(centurion.capturedAmber).isEqualTo(1)
        assertThat(centurion.power).isEqualTo(6)
    }

    @Test
    fun `primus unguis gives each friendly creature 2 power per amber on it, and exalts on reap`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("primus-unguis"); inPlay("troll") }; player2 { } }
        val before = s.p1.creature("troll").power
        s.reap("primus-unguis")
        assertThat(s.p1.creature("primus-unguis").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("troll").power).isEqualTo(before + 2)
    }

    @Test
    fun `tribune pompitus gives each friendly creature 2 power per amber on it`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("tribune-pompitus"); inPlay("lamindra", capturedAmber = 2) }; player2 { inPlay("dextre") } }
        s.fight("tribune-pompitus", "dextre")
        assertThat(s.p1.creature("lamindra").power).isEqualTo(1 + 4)
        assertThat(s.p1.creature("tribune-pompitus").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `senator shrix is exalted and its amber pays for the key`() {
        val s = scenario { player1 { house(House.SAURIAN); amber(5); hand("senator-shrix") }; player2 { } }
        s.play("senator-shrix")
        assertThat(s.p1.creature("senator-shrix").capturedAmber).isEqualTo(1)
        s.nextTurn(House.BROBNAR, House.SAURIAN)
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.creature("senator-shrix").capturedAmber).isZero()
    }

    @Test
    fun `senator bracchus lets amber on any friendly creature pay for the key`() {
        val s = scenario {
            player1 { house(House.SAURIAN); amber(3); inPlay("senator-bracchus"); inPlay("troll", capturedAmber = 3) }
            player2 { }
        }
        s.nextTurn(House.BROBNAR, House.SAURIAN)
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.creature("troll").capturedAmber).isZero()
    }

    @Test
    fun `the callipygian ideal exalts its host and the host's amber pays for the key`() {
        val s = scenario { player1 { house(House.SAURIAN); amber(5); inPlay("troll"); hand("the-callipygian-ideal") }; player2 { } }
        s.play("the-callipygian-ideal", target = s.p1.creature("troll").instanceId)
        assertThat(s.p1.creature("troll").capturedAmber).isEqualTo(1)
        s.nextTurn(House.BROBNAR, House.SAURIAN)
        assertThat(s.p1.keys).isEqualTo(1)
    }

    @Test
    fun `without a spender the amber on a creature does not pay for the key`() {
        val s = scenario { player1 { house(House.SAURIAN); amber(5); inPlay("troll", capturedAmber = 3) }; player2 { } }
        s.nextTurn(House.BROBNAR, House.SAURIAN)
        assertThat(s.p1.keys).isZero()
    }

    @Test
    fun `praefectus ludo sends the amber of other destroyed friendly creatures to the supply`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("praefectus-ludo"); inPlay("dust-pixie", capturedAmber = 3) }
            player2 { house(House.BROBNAR); inPlay("krump"); }
        }
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.fight("krump", "dust-pixie")
        assertThat(s.p1.board()).doesNotContain("dust-pixie")
        assertThat(s.p2.amber).isZero()
    }

    @Test
    fun `without praefectus the opponent gets the amber of a destroyed creature`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("dust-pixie", capturedAmber = 3) }
            player2 { house(House.BROBNAR); inPlay("krump"); }
        }
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.fight("krump", "dust-pixie")
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `imperial scutum gives 2 armor and sends the amber to the supply when the host is destroyed`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("dust-pixie", capturedAmber = 2); hand("imperial-scutum") }
            player2 { house(House.BROBNAR); inPlay("krump"); }
        }
        s.play("imperial-scutum", target = s.p1.creature("dust-pixie").instanceId)
        assertThat(s.p1.creature("dust-pixie").armor).isEqualTo(2)
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.fight("krump", "dust-pixie")
        assertThat(s.p1.board()).doesNotContain("dust-pixie")
        assertThat(s.p2.amber).isZero()
    }

    @Test
    fun `odoac captures 1A and while it holds amber the owner's amber cannot be stolen`() {
        val s = scenario {
            player1 { house(House.SAURIAN); hand("odoac-the-patrician"); amber(4) }
            player2 { amber(3); }
        }
        s.play("odoac-the-patrician")
        assertThat(s.p1.creature("odoac-the-patrician").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
        assertThat(com.aember.analyzer.domain.engine.effects.EffectRegistry.cannotBeStolenFrom(
            com.aember.analyzer.engine.support.CoreCardLibrary.create(), s.p1)).isTrue()
        s.p1.creature("odoac-the-patrician").capturedAmber = 0
        assertThat(com.aember.analyzer.domain.engine.effects.EffectRegistry.cannotBeStolenFrom(
            com.aember.analyzer.engine.support.CoreCardLibrary.create(), s.p1)).isFalse()
    }

    @Test
    fun `questor jarta exalts and gains 1A on reap`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("questor-jarta") }; player2 { } }
        s.reap("questor-jarta")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p1.creature("questor-jarta").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `rhetor gallim raises the opponent's key cost on play and on reap`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("rhetor-gallim") }; player2 { } }
        s.play("rhetor-gallim")
        assertThat(s.p2.keyCostNextTurnBonus).isEqualTo(3)
        s.p1.creature("rhetor-gallim").exhausted = false
        s.reap("rhetor-gallim")
        assertThat(s.p2.keyCostNextTurnBonus).isEqualTo(6)
        assertThat(s.p1.creature("rhetor-gallim").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `paraguardian exalts and wards its neighbors on reap`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("gub"); inPlay("paraguardian"); inPlay("shooler") }; player2 { inPlay("lamindra") } }
        s.reap("paraguardian")
        assertThat(s.p1.creature("paraguardian").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("paraguardian").ward).isFalse()
        assertThat(s.p1.creature("gub").ward).isTrue()
        assertThat(s.p1.creature("shooler").ward).isTrue()
        assertThat(s.p2.creature("lamindra").ward).isFalse()
    }

    @Test
    fun `legatus raptor exalts on a fight and readies and uses another friendly creature`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("legatus-raptor"); inPlay("lamindra", exhausted = true) }
            player2 { inPlay("dextre") }
        }
        s.fight("legatus-raptor", "dextre")
        assertThat(s.p1.creature("legatus-raptor").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `cincinnatus rex is destroyed with no enemy creatures`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("cincinnatus-rex") }; player2 { } }
        s.play("cincinnatus-rex")
        assertThat(s.p1.creatures).isEmpty()
        val with = scenario { player1 { house(House.SAURIAN); hand("cincinnatus-rex") }; player2 { inPlay("troll") } }
        with.play("cincinnatus-rex")
        assertThat(with.p1.board()).containsExactly("cincinnatus-rex")
    }

    @Test
    fun `thero centurion captures on play and on fight`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("thero-centurion") }; player2 { amber(4); inPlay("lamindra") } }
        s.play("thero-centurion")
        assertThat(s.p1.creature("thero-centurion").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `city gates captures 2A for a dinosaur and 1A for another creature`() {
        val s = scenario { player1 { house(House.SAURIAN); artifact("city-gates"); inPlay("thero-centurion") }; player2 { amber(5) } }
        s.action("city-gates")
        assertThat(s.p1.creature("thero-centurion").capturedAmber).isEqualTo(2)
        val other = scenario { player1 { house(House.SAURIAN); artifact("city-gates"); inPlay("troll") }; player2 { amber(5) } }
        other.action("city-gates")
        assertThat(other.p1.creature("troll").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `city state interest makes each friendly creature capture 1A`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("troll"); inPlay("krump"); hand("city-state-interest") }; player2 { amber(5) } }
        s.play("city-state-interest")
        assertThat(s.p1.creatures.map { it.capturedAmber }).containsExactly(1, 1)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `crassosaurus captures from both players and stays with 10, or is purged with less`() {
        val s = scenario { player1 { house(House.SAURIAN); amber(5); hand("crassosaurus") }; player2 { amber(5) } }
        s.play("crassosaurus")
        assertThat(s.p1.amber).isZero(); assertThat(s.p2.amber).isZero()
        assertThat(s.p1.creature("crassosaurus").capturedAmber).isEqualTo(10)

        val purged = scenario { player1 { house(House.SAURIAN); amber(1); hand("crassosaurus") }; player2 { amber(3) } }
        purged.play("crassosaurus")
        assertThat(purged.p1.creatures).isEmpty()
        assertThat(purged.p1.purged).contains("crassosaurus")
        assertThat(purged.p1.amber).isZero(); assertThat(purged.p2.amber).isEqualTo(4)
    }

    @Test
    fun `chant of hubris moves 1A from one creature to another`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("troll"); hand("chant-of-hubris") }; player2 { inPlay("lamindra", capturedAmber = 2) } }
        s.play("chant-of-hubris")
        assertThat(s.p2.creature("lamindra").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("troll").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `library of polliasaurus moves 1A from a friendly creature to the pool`() {
        val s = scenario { player1 { house(House.SAURIAN); artifact("library-of-polliasaurus"); inPlay("troll", capturedAmber = 2) }; player2 { } }
        s.action("library-of-polliasaurus")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.creature("troll").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `the golden spiral exalts a friendly creature then readies and uses it`() {
        val s = scenario { player1 { house(House.SAURIAN); artifact("the-golden-spiral"); inPlay("troll", exhausted = true) }; player2 { } }
        s.action("the-golden-spiral")
        assertThat(s.p1.creature("troll").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("troll").exhausted).isTrue()
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `tribute captures 2A on the most powerful friendly creature, and again if exalted`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("troll"); inPlay("lamindra"); hand("tribute") }; player2 { amber(6) } }
        s.play("tribute")
        assertThat(s.p1.creature("troll").capturedAmber).isEqualTo(2 + 1 + 2)
    }

    @Test
    fun `triumph exalts every friendly creature only with no enemy creatures, and forges with 6`() {
        val blocked = scenario { player1 { house(House.SAURIAN); amber(4); inPlay("lamindra"); hand("triumph") }; player2 { inPlay("shooler") } }
        blocked.play("triumph")
        assertThat(blocked.p1.creatures.single().capturedAmber).isZero()

        val few = scenario { player1 { house(House.SAURIAN); amber(4); inPlay("lamindra"); inPlay("troll"); hand("triumph") }; player2 { } }
        few.play("triumph")
        assertThat(few.p1.creatures.map { it.capturedAmber }).containsExactly(1, 1)
        assertThat(few.p1.keys).isZero()

        val six = scenario {
            player1 { house(House.SAURIAN); amber(4); hand("triumph")
                inPlay("lamindra"); inPlay("redlock"); inPlay("urchin"); inPlay("troll"); inPlay("krump"); inPlay("gub") }
            player2 { }
        }
        six.play("triumph")
        assertThat(six.p1.keys).isEqualTo(1)
        assertThat(six.p1.amber).isEqualTo(5)
    }

    @Test
    fun `imperial forge forges at plus 8 reduced by the amber on friendly creatures`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("lamindra"); hand("imperial-forge") }; player2 { amber(1) } }
        s.p1.amber = 14
        s.play("imperial-forge")
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(1)

        val reduced = scenario {
            player1 { house(House.SAURIAN); hand("imperial-forge")
                inPlay("lamindra", capturedAmber = 6); inPlay("redlock", capturedAmber = 4) }
            player2 { inPlay("troll", capturedAmber = 3) }
        }
        reduced.p1.amber = 14
        reduced.play("imperial-forge")
        assertThat(reduced.p1.amber).isEqualTo(11)

        val free = scenario {
            player1 { house(House.SAURIAN); hand("imperial-forge")
                inPlay("lamindra", capturedAmber = 7); inPlay("redlock", capturedAmber = 13) }
            player2 { }
        }
        free.p1.amber = 14
        free.play("imperial-forge")
        assertThat(free.p1.amber).isEqualTo(15)
    }

    @Test
    fun `exile gives control of a friendly creature to the opponent`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("troll"); hand("exile") }; player2 { } }
        s.play("exile")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.board()).containsExactly("troll")
        assertThat(s.p2.creature("troll").controllerIndex).isEqualTo(1)
    }

    @Test
    fun `good of the many destroys creatures that share no trait with another creature on their side`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("troll"); inPlay("krump"); inPlay("lamindra"); hand("good-of-the-many") }
            player2 { inPlay("troll"); inPlay("dextre") }
        }
        s.play("good-of-the-many")
        // troll and krump are both Giants, lamindra stands alone among them; the enemy troll and dextre share nothing
        assertThat(s.p1.board()).containsExactlyInAnyOrder("troll", "krump")
        assertThat(s.p2.creatures).isEmpty()
    }

    @Test
    fun `regrettable meteor destroys each dinosaur and each creature with power over 5`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("thero-centurion"); inPlay("lamindra"); hand("regrettable-meteor") }
            player2 { inPlay("troll"); inPlay("dextre") }
        }
        s.play("regrettable-meteor")
        assertThat(s.p1.board()).containsExactly("lamindra")
        assertThat(s.p2.board()).containsExactly("dextre")
    }

    @Test
    fun `tertiate destroys a third of each side, rounding up`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("lamindra"); inPlay("urchin"); inPlay("redlock"); inPlay("gub"); hand("tertiate") }
            player2 { inPlay("troll"); inPlay("krump"); inPlay("dextre") }
        }
        s.play("tertiate")
        assertThat(s.p1.creatures).hasSize(2)
        assertThat(s.p2.creatures).hasSize(2)
    }

    @Test
    fun `saury about that destroys a creature and its controller gains 1A`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("saury-about-that") }; player2 { inPlay("troll") } }
        s.play("saury-about-that")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `sic semper tyrannosaurus takes the amber of the most powerful creature and destroys it`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("lamindra"); hand("sic-semper-tyrannosaurus") }; player2 { inPlay("troll", capturedAmber = 3) } }
        s.play("sic-semper-tyrannosaurus")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isZero()
    }

    @Test
    fun `stomp deals 5 damage and exalts a friendly creature if it destroys`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("lamindra"); hand("stomp") }; player2 { inPlay("dextre") } }
        s.play("stomp")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.creature("lamindra").capturedAmber).isEqualTo(1)
        val survivor = scenario { player1 { house(House.SAURIAN); inPlay("lamindra"); hand("stomp") }; player2 { inPlay("troll") } }
        survivor.play("stomp")
        assertThat(survivor.p1.creature("lamindra").capturedAmber).isZero()
    }

    @Test
    fun `phalanx strike deals damage equal to the friendly creatures`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("lamindra"); inPlay("urchin"); hand("phalanx-strike") }; player2 { inPlay("dextre") } }
        s.play("phalanx-strike")
        assertThat(s.p2.creatures).isEmpty()
    }

    @Test
    fun `spartasaur destroys every non dinosaur creature after a friendly creature is destroyed`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("spartasaur"); inPlay("lamindra") }
            player2 { house(House.BROBNAR); inPlay("krump"); inPlay("troll") }
        }
        s.endTurn(); s.chooseHouse(House.BROBNAR)
        s.p1.creature("lamindra").damage = 2
        s.fight("krump", "lamindra")
        assertThat(s.p1.board()).containsExactly("spartasaur")
        assertThat(s.p2.creatures).isEmpty()
    }

    @Test
    fun `spartasaur gains 2A when it fights`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("spartasaur") }; player2 { inPlay("lamindra") } }
        s.fight("spartasaur", "lamindra")
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `terrordactyl enters stunned, deals only 4 when fighting, and hits the neighbors of its target`() {
        val s = scenario { player1 { house(House.SAURIAN); hand("terrordactyl") }; player2 { } }
        s.play("terrordactyl")
        assertThat(s.p1.creature("terrordactyl").stun).isTrue()
        val f = scenario {
            player1 { house(House.SAURIAN); inPlay("terrordactyl") }
            player2 { inPlay("dust-pixie"); inPlay("bumpsy"); inPlay("krump") }
        }
        f.fight("terrordactyl", "bumpsy")
        assertThat(f.p2.creature("bumpsy").damage).isEqualTo(4)
        assertThat(f.p2.board()).doesNotContain("dust-pixie")
        assertThat(f.p2.creature("krump").damage).isEqualTo(4)
    }

    @Test
    fun `orator hissaro readies and exalts its neighbors, which count as Saurian for the turn`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("troll", exhausted = true); hand("orator-hissaro") }; player2 { } }
        s.play("orator-hissaro", flank = 1)
        val troll = s.p1.creature("troll")
        assertThat(troll.exhausted).isFalse()
        assertThat(troll.capturedAmber).isEqualTo(1)
        assertThat(troll.house).isEqualTo(House.SAURIAN)
    }

    @Test
    fun `philophosaurus archives 1, takes 1 and discards 1 of the top 3 cards`() {
        val s = scenario { player1 { house(House.SAURIAN); inPlay("philophosaurus"); deck("troll", "krump", "dextre", "urchin") }; player2 { } }
        val hand = s.p1.hand.size
        s.reap("philophosaurus")
        assertThat(s.p1.hand.size).isEqualTo(hand + 1)
        assertThat(s.p1.archives).hasSize(1)
        assertThat(s.p1.discard).hasSize(1)
    }

    @Test
    fun `saurus rex in the center exalts and searches for a Saurian card`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("lamindra"); inPlay("saurus-rex"); inPlay("troll"); deck("tertiate", "krump") }
            player2 { }
        }
        val hand = s.p1.hand.size
        s.reap("saurus-rex")
        assertThat(s.p1.creature("saurus-rex").capturedAmber).isEqualTo(1)
        assertThat(s.p1.hand).contains("tertiate")
        assertThat(s.p1.hand.size).isEqualTo(hand + 1)
        val edge = scenario { player1 { house(House.SAURIAN); inPlay("saurus-rex"); inPlay("troll"); deck("tertiate") }; player2 { } }
        edge.reap("saurus-rex")
        assertThat(edge.p1.creature("saurus-rex").capturedAmber).isZero()
    }
}
