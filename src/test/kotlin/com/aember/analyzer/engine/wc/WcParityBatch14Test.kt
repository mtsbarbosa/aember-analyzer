package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.TurnPhases
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 14: Philophosaurus, Paraguardian, No Safety in Numbers, Mug, Mini Groupthink
 * Tank and Mab the Mad.
 */
class WcParityBatch14Test {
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

    /** Answers the card choosers in order; each answer lists card ids to take, in click order. */
    private fun Scenario.chooses(vararg answers: List<String>): MutableList<List<String>> {
        val left = answers.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.cardChooser = { _, options ->
            offered += options.toList()
            val want = left.removeFirstOrNull() ?: emptyList()
            want.map { options.indexOf(it) }
        }
        return offered
    }

    // ---- philophosaurus
    private fun philo() = scenario {
        player1 { house(House.SAURIAN); amber(4); inPlay("philophosaurus"); hand("brain-eater"); deck("shadow-self", "urchin", "titan-mechanic", *filler) }
        player2 { amber(8); inPlay("bumpsy"); deck(*filler) }
    }

    @Test
    fun `philophosaurus can be declined`() {
        val s = philo()
        s.confirms(false)
        s.reap("philophosaurus")
        assertThat(s.p1.archives).isEmpty()
        assertThat(s.p1.library.take(3)).containsExactly("shadow-self", "urchin", "titan-mechanic")
    }

    @Test
    fun `philophosaurus archives one of the top 3, adds one of the other 2 to hand and discards the last`() {
        val s = philo()
        val offered = s.chooses(listOf("urchin"), listOf("shadow-self"))
        s.reap("philophosaurus")
        assertThat(offered[0]).containsExactly("shadow-self", "urchin", "titan-mechanic")
        assertThat(offered[1]).containsExactly("shadow-self", "titan-mechanic")
        assertThat(s.p1.archives).containsExactly("urchin")
        assertThat(s.p1.hand).contains("shadow-self")
        assertThat(s.p1.discard).containsExactly("titan-mechanic")
    }

    // ---- paraguardian
    private fun para() = scenario {
        player1 { house(House.SAURIAN); inPlay("gub"); inPlay("paraguardian"); inPlay("shooler"); deck(*filler) }
        player2 { inPlay("lamindra"); deck(*filler) }
    }

    @Test
    fun `paraguardian exalts itself and wards its neighbors`() {
        val s = para()
        s.confirms(true)
        s.reap("paraguardian")
        assertThat(s.p1.creature("paraguardian").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("paraguardian").ward).isFalse()
        assertThat(s.p1.creature("shooler").ward).isTrue()
        assertThat(s.p1.creature("gub").ward).isTrue()
        assertThat(s.p2.creature("lamindra").ward).isFalse()
    }

    @Test
    fun `paraguardian wards nothing when the exalt is declined`() {
        val s = para()
        s.confirms(false)
        s.reap("paraguardian")
        assertThat(s.p1.creature("paraguardian").capturedAmber).isEqualTo(0)
        assertThat(s.p1.creatures.none { it.ward }).isTrue()
    }

    // ---- no-safety-in-numbers
    @Test
    fun `no safety in numbers deals no damage when no house has 3 creatures`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("troll"); inPlay("krump"); hand("no-safety-in-numbers"); deck(*filler) }
            player2 { amber(4); inPlay("lamindra"); inPlay("shooler"); hand("gub"); deck(*filler) }
        }
        s.play("no-safety-in-numbers")
        assertThat((s.p1.creatures + s.p2.creatures).sumOf { it.damage }).isEqualTo(0)
    }

    @Test
    fun `no safety in numbers deals 3 damage to each creature of a house with 3 or more creatures`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("troll"); inPlay("krump"); inPlay("groggins"); inPlay("dodger"); hand("no-safety-in-numbers"); deck(*filler) }
            player2 { amber(4); inPlay("lamindra"); inPlay("shooler"); inPlay("redlock"); inPlay("gub"); inPlay("faygin"); hand("snudge"); deck(*filler) }
        }
        s.play("no-safety-in-numbers")
        listOf("troll", "krump", "groggins", "dodger").forEach { assertThat(s.p1.creature(it).damage).isEqualTo(3) }
        assertThat(s.p2.discard).contains("lamindra", "redlock", "faygin")
        assertThat(s.p2.creature("gub").damage).isEqualTo(0)
        assertThat(s.p2.creature("shooler").damage).isEqualTo(0)
    }

    // ---- mug
    @Test
    fun `mug gives its amber icon and nothing else when no creature is in play`() {
        val s = scenario {
            player1 { house(House.SHADOWS); hand("mug", "flaxia", "troll"); deck(*filler) }
            player2 { hand("lamindra", "krump"); deck(*filler) }
        }
        s.play("mug")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    private fun mug(target: String): Scenario {
        val s = scenario {
            player1 { house(House.SHADOWS); amber(1); inPlay("flaxia"); inPlay("troll"); hand("mug"); deck(*filler) }
            player2 { amber(4); inPlay("lamindra"); inPlay("krump"); deck(*filler) }
        }
        s.p1.creature("flaxia").capturedAmber = 2
        s.p2.creature("krump").capturedAmber = 1
        val offered = s.picks(target)
        s.play("mug")
        assertThat(offered.single()).containsExactlyInAnyOrder("flaxia", "troll", "lamindra", "krump")
        return s
    }

    @Test
    fun `mug moves 1 amber from a friendly creature and damages it`() {
        val s = mug("flaxia")
        assertThat(s.p1.creature("flaxia").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("flaxia").damage).isEqualTo(2)
        assertThat(s.p2.creature("krump").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `mug moves 1 amber from an enemy creature and damages it`() {
        val s = mug("krump")
        assertThat(s.p2.creature("krump").capturedAmber).isEqualTo(0)
        assertThat(s.p2.creature("krump").damage).isEqualTo(2)
        assertThat(s.p1.creature("flaxia").capturedAmber).isEqualTo(2)
        assertThat(s.p1.amber).isEqualTo(3)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `mug damages a creature without amber and moves nothing`() {
        val s = mug("troll")
        assertThat(s.p1.creature("troll").damage).isEqualTo(2)
        assertThat(s.p2.creature("krump").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("flaxia").capturedAmber).isEqualTo(2)
        assertThat(s.p1.amber).isEqualTo(2)
    }

    // ---- mini-groupthink-tank
    private fun tankBoard(play: Boolean) = scenario {
        player1 {
            house(House.LOGOS); inPlay("lamindra"); inPlay("dextre"); inPlay("groupthink-tank")
            if (play) hand("mini-groupthink-tank") else inPlay("mini-groupthink-tank")
            deck(*filler)
        }
        player2 { amber(3); inPlay("spyyyder"); inPlay("shooler"); inPlay("gub"); inPlay("skullion"); inPlay("archimedes"); inPlay("zorg"); deck(*filler) }
    }

    @Test
    fun `mini groupthink tank deals 8 damage on play to an enemy creature with 2 neighbors of its house`() {
        val s = tankBoard(true)
        val offered = s.picks("gub")
        s.play("mini-groupthink-tank")
        assertThat(offered.single()).containsExactlyInAnyOrder("groupthink-tank", "shooler", "gub")
        assertThat(s.p2.discard).contains("gub")
    }

    @Test
    fun `mini groupthink tank can hit a friendly creature on play`() {
        val s = tankBoard(true)
        s.picks("groupthink-tank")
        s.play("mini-groupthink-tank")
        assertThat(s.p1.discard).contains("groupthink-tank")
    }

    @Test
    fun `mini groupthink tank deals 8 damage when it reaps`() {
        val s = tankBoard(false)
        val offered = s.picks("gub")
        s.reap("mini-groupthink-tank")
        assertThat(offered.single()).containsExactlyInAnyOrder("groupthink-tank", "shooler", "gub")
        assertThat(s.p2.discard).contains("gub")
    }

    @Test
    fun `mini groupthink tank deals 8 damage when it fights`() {
        val s = tankBoard(false)
        val offered = s.picks("gub")
        s.fight("mini-groupthink-tank", "archimedes")
        assertThat(offered.single()).containsExactlyInAnyOrder("groupthink-tank", "shooler", "gub")
        assertThat(s.p2.discard).contains("gub")
    }

    // ---- mab-the-mad
    @Test
    fun `mab the mad shuffles itself into the deck when it reaps`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("mab-the-mad"); inPlay("snufflegator"); inPlay("duskwitch"); hand("low-dawn", "dew-faerie"); deck(*filler) }
            player2 { inPlay("mighty-tiger"); inPlay("grabber-jammer"); deck(*filler) }
        }
        s.reap("mab-the-mad")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.creatures.map { it.cardId }).doesNotContain("mab-the-mad")
        assertThat(s.p1.library).contains("mab-the-mad")
    }
}
