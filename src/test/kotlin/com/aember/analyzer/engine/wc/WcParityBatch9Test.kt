package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 9: The Callipygian Ideal, Light of the Archons, Legatus Raptor, Lay of the Land,
 * Kymoor Eclipse and Kirby's Blaster. BLOCKED: Light of the Archons with Explo-Rover as an upgrade (its upgrade mode is
 * not modelled), the forge-key and spend-amount prompts of The Callipygian Ideal (the engine pays the cost itself) and
 * the choice of the use in Legatus Raptor's spec (it reaps, ours takes the best use, which is the fight).
 */
class WcParityBatch9Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    private fun Scenario.picks(vararg ids: String): MutableList<List<String>> {
        val left = ids.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.creaturePicker = { _, _, options: List<InPlayCard> ->
            offered += options.map { it.cardId }
            val want = left.removeFirstOrNull()
            options.firstOrNull { it.cardId == want }
        }
        return offered
    }

    private fun Scenario.confirms(vararg answers: Boolean) {
        val left = answers.toMutableList()
        game.confirmChooser = { _, _ -> left.removeFirstOrNull() }
    }

    // ---- the-callipygian-ideal
    private fun ideal() = scenario {
        player1 { house(House.SAURIAN); amber(5); inPlay("troll"); hand("the-callipygian-ideal"); deck(*filler) }
        player2 { artifact("the-sting"); hand("urchin"); deck(*filler) }
    }.also { it.play("the-callipygian-ideal", target = it.p1.creature("troll").instanceId) }

    @Test
    fun `callipygian ideal exalts the creature it is attached to`() {
        assertThat(ideal().p1.creature("troll").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `callipygian ideal pays for a key with the amber on its creature`() {
        val s = ideal()
        s.endTurn(); s.chooseHouse(House.SHADOWS); s.endTurn()
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p1.creature("troll").capturedAmber).isEqualTo(0)
    }

    @Test
    fun `callipygian ideal forges the third key and wins`() {
        val s = ideal()
        s.p1.keys = 2
        s.p1.creature("troll").capturedAmber = 3
        s.endTurn(); s.chooseHouse(House.SHADOWS); s.endTurn()
        assertThat(s.p1.keys).isEqualTo(3)
        com.aember.analyzer.domain.engine.TurnPhases.checkGameOver(s.game)
        assertThat(s.game.winnerIndex).isEqualTo(0)
    }

    // ---- light-of-the-archons
    @Test
    fun `light of the archons gives power and armor for each upgrade on the creature`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("light-of-the-archons", "force-field", "explo-rover"); inPlay("techivore-pulpate"); deck(*filler) }
            player2 { amber(2); inPlay("lamindra"); inPlay("krump"); deck(*filler) }
        }
        val host = s.p1.creature("techivore-pulpate")
        assertThat(host.power).isEqualTo(5)
        assertThat(host.armor).isEqualTo(0)
        s.play("light-of-the-archons", target = host.instanceId)
        assertThat(host.power).isEqualTo(6)
        assertThat(host.armor).isEqualTo(1)
        s.play("force-field", target = host.instanceId)
        assertThat(host.power).isEqualTo(7)
        assertThat(host.armor).isEqualTo(2)
        s.playUpgrade("explo-rover", host.instanceId)
        assertThat(host.power).isEqualTo(8)
        assertThat(host.armor).isEqualTo(3)
    }

    // ---- legatus-raptor
    private fun raptor() = scenario {
        player1 { house(House.SAURIAN); inPlay("legatus-raptor"); inPlay("crassosaurus", exhausted = true); deck(*filler) }
        player2 { inPlay("nexus"); inPlay("dodger"); deck(*filler) }
    }

    @Test
    fun `legatus raptor exalts itself then readies and uses another friendly creature`() {
        val s = raptor()
        val offered = s.picks("crassosaurus")
        s.confirms(true)
        s.fight("legatus-raptor", "nexus")
        assertThat(s.p1.creature("legatus-raptor").capturedAmber).isEqualTo(1)
        assertThat(offered.flatten().toSet()).isEqualTo(setOf("crassosaurus"))
        assertThat(s.p1.creature("crassosaurus").exhausted).isTrue()
        // keyteki lets the player pick the use (the spec reaps); ours picks the best one, here the fight that kills Nexus
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("dodger")
    }

    @Test
    fun `legatus raptor can decline the exalt and skip the follow-up`() {
        val s = raptor()
        s.confirms(false)
        s.fight("legatus-raptor", "nexus")
        assertThat(s.p1.creature("legatus-raptor").capturedAmber).isEqualTo(0)
        assertThat(s.p1.creature("crassosaurus").exhausted).isTrue()
        assertThat(s.p1.amber).isEqualTo(0)
    }

    // ---- lay-of-the-land
    private fun lay(top: List<String>) = scenario {
        player1 { house(House.STAR_ALLIANCE); amber(4); inPlay("krump"); hand("lay-of-the-land", "brain-eater"); deck(*top.toTypedArray()) }
        player2 { amber(8); inPlay("bumpsy"); deck(*filler) }
    }

    @Test
    fun `lay of the land arranges the top three cards and draws the top one`() {
        val s = lay(listOf("troll", "bumpsy", "titan-mechanic", "dust-pixie"))
        val offered = mutableListOf<List<String>>()
        s.game.cardChooser = { _, options -> offered += options; listOf(1, 0) } // bumpsy first (deepest), then troll
        s.play("lay-of-the-land")
        assertThat(offered.single()).containsExactly("troll", "bumpsy", "titan-mechanic")
        assertThat(s.p1.hand).contains("titan-mechanic")
        assertThat(s.p1.library.take(2)).containsExactly("troll", "bumpsy")
    }

    @Test
    fun `lay of the land with two cards in the deck arranges both`() {
        val s = lay(listOf("troll", "bumpsy"))
        s.game.cardChooser = { _, _ -> listOf(1) } // bumpsy deepest, troll on top
        s.play("lay-of-the-land")
        assertThat(s.p1.hand).contains("troll")
        assertThat(s.p1.library).containsExactly("bumpsy")
    }

    @Test
    fun `lay of the land with one card in the deck just draws it`() {
        val s = lay(listOf("bumpsy"))
        s.play("lay-of-the-land")
        assertThat(s.p1.hand).contains("bumpsy")
        assertThat(s.p1.library).isEmpty()
    }

    @Test
    fun `lay of the land with an empty deck draws nothing`() {
        val s = lay(emptyList())
        s.play("lay-of-the-land")
        assertThat(s.p1.hand).hasSize(1)
        assertThat(s.p1.library).isEmpty()
        assertThat(s.p1.discard).contains("lay-of-the-land")
    }

    // ---- kymoor-eclipse
    @Test
    fun `kymoor eclipse shuffles each flank creature into its owner's deck`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("flaxia"); inPlay("valdr"); inPlay("troll"); hand("kymoor-eclipse"); deck(*filler) }
            player2 { inPlay("lamindra"); inPlay("gub"); inPlay("spyyyder"); inPlay("streke"); deck(*filler) }
        }
        s.play("kymoor-eclipse")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("valdr")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("gub", "spyyyder")
        assertThat(s.p1.library).contains("flaxia", "troll")
        assertThat(s.p2.library).contains("lamindra", "streke")
    }

    // ---- kirby-s-blaster
    private fun blaster(vararg friends: String) = scenario {
        player1 { house(House.STAR_ALLIANCE); hand("kirby-s-blaster"); inPlay("techivore-pulpate"); friends.forEach { inPlay(it) }; deck(*filler) }
        player2 { amber(2); inPlay("lamindra"); inPlay("krump"); deck(*filler) }
    }

    private fun Scenario.attach(host: String) = play("kirby-s-blaster", target = p1.creature(host).instanceId)

    @Test
    fun `blaster draws 2 cards when attached to its officer`() {
        val s = blaster("com-officer-kirby")
        s.attach("com-officer-kirby")
        assertThat(s.p1.hand).hasSize(2)
    }

    @Test
    fun `blaster draws nothing when attached to another creature`() {
        val s = blaster("com-officer-kirby")
        s.attach("techivore-pulpate")
        assertThat(s.p1.hand).isEmpty()
    }

    @Test
    fun `blaster can be declined on reap`() {
        val s = blaster("com-officer-kirby")
        s.attach("techivore-pulpate")
        s.confirms(false)
        s.reap("techivore-pulpate")
        assertThat(s.p2.creature("krump").damage).isEqualTo(0)
        assertThat(s.p1.creature("techivore-pulpate").upgrades).hasSize(1)
    }

    @Test
    fun `blaster deals 2 damage to any creature on reap`() {
        val s = blaster("com-officer-kirby")
        s.attach("techivore-pulpate")
        s.confirms(true, false)
        val offered = s.picks("krump")
        s.reap("techivore-pulpate")
        assertThat(offered.single()).containsExactlyInAnyOrder("com-officer-kirby", "techivore-pulpate", "lamindra", "krump")
        assertThat(s.p2.creature("krump").damage).isEqualTo(2)
    }

    @Test
    fun `blaster deals 2 damage to any creature on fight`() {
        val s = blaster("com-officer-kirby")
        s.attach("techivore-pulpate")
        s.confirms(true, false)
        s.picks("krump")
        s.fight("techivore-pulpate", "lamindra")
        assertThat(s.p2.creature("krump").damage).isEqualTo(2)
    }

    @Test
    fun `blaster moves to its officer on reap and draws 2`() {
        val s = blaster("com-officer-kirby")
        s.attach("techivore-pulpate")
        s.confirms(true, true)
        val offered = s.picks("com-officer-kirby")
        s.reap("techivore-pulpate")
        assertThat(offered.single()).containsExactly("com-officer-kirby")
        assertThat(s.p1.hand).hasSize(2)
        assertThat(s.p1.creature("com-officer-kirby").upgrades).hasSize(1)
        assertThat(s.p1.creature("techivore-pulpate").upgrades).isEmpty()
    }

    @Test
    fun `blaster moves to its officer on fight and draws 2`() {
        val s = blaster("com-officer-kirby")
        s.attach("techivore-pulpate")
        s.confirms(true, true)
        s.picks("com-officer-kirby")
        s.fight("techivore-pulpate", "lamindra")
        assertThat(s.p1.hand).hasSize(2)
        assertThat(s.p1.creature("com-officer-kirby").upgrades).hasSize(1)
    }

    @Test
    fun `blaster choosing to move without an officer in play does nothing`() {
        val s = blaster()
        s.attach("techivore-pulpate")
        s.confirms(true, true)
        s.reap("techivore-pulpate")
        assertThat(s.p1.creature("techivore-pulpate").upgrades).hasSize(1)
        assertThat(s.p2.creatures.sumOf { it.damage }).isEqualTo(0)
        assertThat(s.p1.hand).isEmpty()
    }

    @Test
    fun `blaster deals damage when no officer is in play`() {
        val s = blaster()
        s.attach("techivore-pulpate")
        s.picks("krump")
        s.reap("techivore-pulpate")
        assertThat(s.p2.creature("krump").damage).isEqualTo(2)
    }

    @Test
    fun `blaster does not move between officers of the same name`() {
        val s = blaster("com-officer-kirby", "com-officer-kirby")
        val first = s.p1.creatures.first { it.cardId == "com-officer-kirby" }
        s.play("kirby-s-blaster", target = first.instanceId)
        s.confirms(true, true)
        s.reap("com-officer-kirby")
        assertThat(first.upgrades).hasSize(1)
    }
}
