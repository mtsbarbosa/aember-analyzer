package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** keyteki specs of `test/server/cards/03-WC` for the Brobnar cards (batch B4). */
class WcBrobnarTest {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }

    @Test
    fun `ballcano deals 4 to each creature and gains 2 chains`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("troll"); inPlay("lamindra"); hand("ballcano") }; player2 { inPlay("krump"); inPlay("dextre") } }
        s.play("ballcano")
        assertThat(s.p1.board()).containsExactly("troll")
        assertThat(s.p2.board()).containsExactly("krump")
        assertThat(s.p1.creature("troll").damage).isEqualTo(4)
        assertThat(s.p1.chains).isEqualTo(2)
    }

    @Test
    fun `berserker slam deals 4 to a flank creature and its controller loses 1A when it dies`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("berserker-slam") }; player2 { amber(3); inPlay("lamindra"); inPlay("troll"); inPlay("dextre") } }
        s.play("berserker-slam")
        assertThat(s.p2.board()).containsExactly("lamindra", "troll")
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `gron nine toes gets 4 power while damaged`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("gron-nine-toes", damage = 2) }; player2 { } }
        s.chooseHouse(House.BROBNAR)
        assertThat(s.p1.creature("gron-nine-toes").power).isEqualTo(9)
    }

    @Test
    fun `narp's neighbors cannot reap`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("troll"); inPlay("narp"); inPlay("krump") }; player2 { } }
        val reaps = com.aember.analyzer.domain.engine.action.ActionGenerator(com.aember.analyzer.engine.support.CoreCardLibrary.create()).let { gen ->
            s.chooseHouse(House.BROBNAR)
            gen.generate(s.game).filterIsInstance<com.aember.analyzer.domain.engine.action.UseCreatureAction>()
                .filter { it.useType is com.aember.analyzer.domain.engine.action.ReapUse }
        }
        assertThat(reaps.map { s.p1.creatures.single { c -> c.instanceId == it.instanceId }.cardId }).containsExactly("narp")
    }

    @Test
    fun `stilt kin fights after a giant is played next to it`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("stilt-kin"); hand("troll") }; player2 { inPlay("dextre") } }
        s.play("troll", flank = 1)
        assertThat(s.p2.creature("dextre").damage).isGreaterThan(0)
    }

    @Test
    fun `warrior's refrain stuns each creature with power 3 or lower`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("lamindra"); hand("warriors--refrain") }; player2 { inPlay("troll"); inPlay("dextre") } }
        s.play("warriors--refrain")
        assertThat(s.p1.creature("lamindra").stun).isTrue()
        assertThat(s.p2.creature("dextre").stun).isTrue()
        assertThat(s.p2.creature("troll").stun).isFalse()
    }

    @Test
    fun `alaka enters play ready only after a creature fought this turn`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("krump"); hand("alaka") }; player2 { inPlay("dextre") } }
        s.play("alaka")
        assertThat(s.p1.creature("alaka").exhausted).isTrue()
        val f = scenario { player1 { house(House.BROBNAR); inPlay("krump"); hand("alaka") }; player2 { inPlay("dextre") } }
        f.fight("krump", "dextre")
        f.play("alaka")
        assertThat(f.p1.creature("alaka").exhausted).isFalse()
    }

    @Test
    fun `a brew gives a creature two power counters`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("troll"); hand("narp-s-brew") }; player2 { } }
        s.play("narp-s-brew")
        assertThat(s.p1.creature("troll").power).isEqualTo(10)
    }

    @Test
    fun `mega ganger chieftain readies and fights with a neighbor`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("krump"); hand("mega-ganger-chieftain") }; player2 { inPlay("dextre") } }
        s.play("mega-ganger-chieftain", flank = 1)
        assertThat(s.p2.creatures).isEmpty()
    }

    @Test
    fun `mega groke makes the opponent lose 1A when it fights`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("mega-groke") }; player2 { amber(3); inPlay("dextre") } }
        s.fight("mega-groke", "dextre")
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `power of fire sacrifices a friendly creature and each player loses half its power`() {
        val s = scenario { player1 { house(House.BROBNAR); amber(5); inPlay("troll"); hand("power-of-fire") }; player2 { amber(5) } }
        s.play("power-of-fire")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(1)
        assertThat(s.p1.chains).isEqualTo(1)
    }

    @Test
    fun `gravelguts gets two power counters when it destroys an enemy in a fight`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("gravelguts") }; player2 { inPlay("dextre") } }
        s.fight("gravelguts", "dextre")
        assertThat(s.p1.creature("gravelguts").power).isEqualTo(7)
    }

    @Test
    fun `guji deals 6 to a dinosaur and 2 to another creature`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("guji-dinosaur-hunter") }; player2 { inPlay("troll") } }
        s.useAbility("guji-dinosaur-hunter", "Deal 2D to a creature. Deal 6D instead if it is a Dinosaur creature or has A on it")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
    }

    @Test
    fun `igon the terrible destroys itself unless igon the green was purged`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("igon-the-terrible") }; player2 { } }
        s.play("igon-the-terrible")
        assertThat(s.p1.creatures).isEmpty()
        val purged = scenario { player1 { house(House.BROBNAR); hand("igon-the-terrible"); purged("igon-the-green") }; player2 { } }
        purged.play("igon-the-terrible")
        assertThat(purged.p1.board()).containsExactly("igon-the-terrible")
    }

    @Test
    fun `kaloch gives skirmish to friendly creatures while in the center`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("troll"); inPlay("kaloch-stonefather"); inPlay("krump") }; player2 { } }
        s.chooseHouse(House.BROBNAR)
        assertThat(s.p1.creatures.all { it.keywords.containsKey("skirmish") }).isTrue()
        val off = scenario { player1 { house(House.BROBNAR); inPlay("kaloch-stonefather"); inPlay("troll") }; player2 { } }
        off.chooseHouse(House.BROBNAR)
        assertThat(off.p1.creature("troll").keywords.containsKey("skirmish")).isFalse()
    }

    @Test
    fun `nogi smartfist draws 2 and discards 2 at random`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("nogi-smartfist"); hand("punch", "punch"); deck("troll", "krump", "dextre", "urchin", "troll", "krump", "dextre", "urchin") }; player2 { inPlay("dextre") } }
        s.fight("nogi-smartfist", "dextre")
        assertThat(s.p1.hand).hasSize(2)
        assertThat(s.p1.discard).hasSize(2)
    }

    @Test
    fun `overrun makes the opponent lose 2A after 3 enemy creatures were destroyed`() {
        val s = scenario { player1 { house(House.BROBNAR); hand("overrun") }; player2 { amber(5) } }
        s.p2.creaturesDestroyedThisTurn = 3
        s.play("overrun")
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `ragnarok stops reaping, pays for fights and destroys each creature at the end of the turn`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("krump"); hand("ragnarok") }; player2 { inPlay("dextre"); inPlay("troll") } }
        s.play("ragnarok")
        s.fight("krump", "dextre")
        assertThat(s.p1.amber).isEqualTo(1)
        s.endTurn()
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.creatures).isEmpty()
    }

    @Test
    fun `shattered throne makes a creature that fought capture 1A`() {
        val s = scenario { player1 { house(House.BROBNAR); artifact("shattered-throne"); inPlay("krump") }; player2 { amber(2); inPlay("dextre") } }
        s.fight("krump", "dextre")
        assertThat(s.p1.creature("krump").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `ragwarg damages only the first creature that reaps each turn`() {
        val s = scenario { player1 { house(House.BROBNAR); artifact("ragwarg"); inPlay("troll"); inPlay("krump") }; player2 { } }
        s.reap("troll")
        s.reap("krump")
        assertThat(s.p1.creature("troll").damage).isEqualTo(2)
        assertThat(s.p1.creature("krump").damage).isZero()
    }

    @Test
    fun `the big one blows up with 10 fuse counters`() {
        val s = scenario { player1 { house(House.BROBNAR); artifact("the-big-one"); inPlay("troll") }; player2 { inPlay("krump") } }
        s.p1.artifacts.single().counters["fuse"] = 9
        s.p1.hand += "troll"
        s.play("troll")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.artifacts).isEmpty()
    }

    @Test
    fun `timequake shuffles friendly cards in play into the deck and draws that many`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("troll"); inPlay("krump"); hand("timequake"); deck("punch", "punch", "punch", "punch", "punch", "punch", "punch", "punch") }; player2 { } }
        s.play("timequake")
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.hand).hasSize(2)
    }

    @Test
    fun `the grim reaper purges an enemy and a friendly creature when it reaps`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("the-grim-reaper"); inPlay("lamindra") }; player2 { inPlay("troll") } }
        s.reap("the-grim-reaper")
        assertThat(s.p2.creatures).isEmpty()
        assertThat(s.p1.board()).containsExactly("the-grim-reaper")
        assertThat(s.p1.purged).contains("lamindra")
    }

    @Test
    fun `orb of wonder searches the deck for a card`() {
        val s = scenario { player1 { house(House.BROBNAR); artifact("orb-of-wonder"); deck("punch", "troll", "krump") }; player2 { } }
        s.useAbility("orb-of-wonder", "Omni")
        assertThat(s.p1.artifacts).isEmpty()
        assertThat(s.p1.hand).hasSize(1)
    }

    @Test
    fun `valoocanth exhausts an enemy creature and its neighbors`() {
        val s = scenario { player1 { house(House.BROBNAR); inPlay("valoocanth") }; player2 { inPlay("troll"); inPlay("krump"); inPlay("dextre") } }
        s.reap("valoocanth")
        assertThat(s.p2.creatures.count { it.exhausted }).isGreaterThanOrEqualTo(2)
    }
}
