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
 * keyteki specs of 03-WC, parity batch 13: City-State Interest, Breaker Hill, Ballcano, Warriors' Refrain, Vineapple
 * Tree, Velum, Unnatural Selection, Triumph, The Quiet Anvil, Symon, The Golden Spiral and Senator Bracchus.
 */
class WcParityBatch13Test {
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

    /** Answers the card choosers in order; each answer lists card ids to take, in click order. */
    private fun Scenario.chooses(vararg answers: List<String>): MutableList<List<String>> {
        val left = answers.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.cardChooser = { _, options ->
            offered += options
            val want = left.removeFirstOrNull() ?: emptyList()
            want.map { options.indexOf(it) }
        }
        return offered
    }

    // ---- city-state-interest
    private fun cityState(oppAmber: Int) = scenario {
        player1 { house(House.SAURIAN); inPlay("troll"); inPlay("valdr"); inPlay("krump"); hand("city-state-interest"); deck(*filler) }
        player2 { amber(oppAmber); inPlay("lamindra"); deck(*filler) }
    }

    @Test
    fun `city-state interest makes each friendly creature capture 1A`() {
        val s = cityState(6)
        s.play("city-state-interest")
        listOf("troll", "valdr", "krump").forEach { assertThat(s.p1.creature(it).capturedAmber).isEqualTo(1) }
        assertThat(s.p2.creature("lamindra").capturedAmber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    @Test
    fun `city-state interest lets the player choose when there is less amber than creatures`() {
        val s = cityState(2)
        val offered = s.chooses(listOf("troll", "valdr"))
        s.play("city-state-interest")
        assertThat(offered.single()).containsExactly("troll", "valdr", "krump")
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p1.creature("troll").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("valdr").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("krump").capturedAmber).isEqualTo(0)
    }

    // ---- breaker-hill
    private fun breakerHill() = scenario {
        player1 { house(House.BROBNAR); inPlay("krump"); inPlay("breaker-hill"); inPlay("troll"); inPlay("cowfyne"); deck(*filler) }
        player2 { amber(3); inPlay("gub"); inPlay("spyyyder"); inPlay("streke"); deck(*filler) }
    }

    @Test
    fun `breaker hill's neighbors gain an action that steals 1A`() {
        val s = breakerHill()
        val steal = "Granted:Steal 1A:${s.p1.creature("breaker-hill").instanceId}"
        s.useAbility("krump", steal)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
        s.useAbility("troll", steal)
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `breaker hill gives no action to a creature that is not a neighbor`() {
        val s = breakerHill()
        s.chooseHouse(House.BROBNAR)
        val cowfyne = s.p1.creature("cowfyne")
        val uses = ActionGenerator(CoreCardLibrary.create()).generate(s.game).filterIsInstance<UseCreatureAction>()
            .filter { it.instanceId == cowfyne.instanceId && it.useType is ActionAbilityUse }
        assertThat(uses).isEmpty()
    }

    // ---- ballcano
    @Test
    fun `ballcano deals 4 damage to each creature and gains 2 chains`() {
        val s = scenario {
            player1 { house(House.BROBNAR); hand("ballcano"); inPlay("urchin"); inPlay("nexus"); deck(*filler) }
            player2 { inPlay("batdrone"); inPlay("mother"); inPlay("zorg"); deck(*filler) }
        }
        s.play("ballcano")
        assertThat(s.p1.discard).contains("urchin", "nexus")
        assertThat(s.p2.discard).contains("batdrone")
        assertThat(s.p2.creature("mother").damage).isEqualTo(4)
        assertThat(s.p2.creature("zorg").damage).isEqualTo(4)
        assertThat(s.p1.chains).isEqualTo(2)
    }

    // ---- warriors--refrain
    @Test
    fun `warriors' refrain stuns each creature with power 3 or lower`() {
        val s = scenario {
            player1 { house(House.BROBNAR); hand("warriors--refrain"); inPlay("urchin"); inPlay("nexus"); inPlay("drummernaut"); inPlay("bingle-bangbang"); deck(*filler) }
            player2 { inPlay("batdrone"); inPlay("mother"); inPlay("zorg"); deck(*filler) }
        }
        s.play("warriors--refrain")
        assertThat(s.p1.creature("urchin").stun).isTrue()
        assertThat(s.p1.creature("nexus").stun).isTrue()
        assertThat(s.p1.creature("drummernaut").stun).isFalse()
        assertThat(s.p1.creature("bingle-bangbang").stun).isTrue()
        assertThat(s.p2.creature("batdrone").stun).isTrue()
        assertThat(s.p2.creature("mother").stun).isFalse()
        assertThat(s.p2.creature("zorg").stun).isFalse()
    }

    // ---- vineapple-tree
    private fun vineapple() = scenario {
        player1 { house(House.UNTAMED); amber(5); artifact("vineapple-tree"); hand("fertility-chant"); deck(*filler) }
        player2 { amber(6); hand("ghostly-hand", "nexus"); deck(*filler) }
    }

    @Test
    fun `vineapple tree puts a growth counter on itself`() {
        val s = vineapple()
        s.useAbility("vineapple-tree", "Put a growth counter on Vineapple Tree")
        assertThat(s.p1.artifacts.single().counters["growth"]).isEqualTo(1)
    }

    @Test
    fun `vineapple tree raises the key cost for each growth counter and loses them when a key is forged`() {
        val s = vineapple()
        s.useAbility("vineapple-tree", "Put a growth counter on Vineapple Tree")
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0) // 6 amber against a cost of 7
        assertThat(s.p2.amber).isEqualTo(6)
        s.chooseHouse(House.SHADOWS)
        s.play("ghostly-hand")
        assertThat(s.p2.amber).isEqualTo(8)
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.useAbility("vineapple-tree", "Put a growth counter on Vineapple Tree")
        assertThat(s.p1.artifacts.single().counters["growth"]).isEqualTo(2)
        s.endTurn() // cost 8: 8 amber forges
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p1.artifacts.single().counters["growth"] ?: 0).isEqualTo(0)
    }

    // ---- velum
    private fun velum() = scenario {
        player1 { house(House.LOGOS); inPlay("velum"); hand("hyde", "dextre", "dextre", "dextre", "troll", "krump"); deck(*filler) }
        player2 { inPlay("groggins"); deck(*filler) }
    }

    @Test
    fun `velum archives 1 card when Hyde is not in play`() {
        val s = velum()
        val offered = s.chooses(listOf("troll"))
        s.reap("velum")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(offered.single()).contains("troll", "krump")
        assertThat(s.p1.archives).containsExactly("troll")
        assertThat(s.p1.creatures.map { it.cardId }).contains("velum")
    }

    @Test
    fun `velum archives 2 cards when Hyde is in play`() {
        val s = velum()
        s.play("hyde")
        s.chooses(listOf("troll", "krump"))
        s.reap("velum")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.archives).containsExactlyInAnyOrder("troll", "krump")
    }

    @Test
    fun `velum is destroyed when Hyde is in hand or in play`() {
        val s = velum()
        s.fight("velum", "groggins")
        assertThat(s.p1.discard).contains("velum")
        assertThat(s.p1.hand).contains("hyde")
        val t = velum()
        t.play("hyde")
        t.fight("velum", "groggins")
        assertThat(t.p1.discard).contains("velum")
        assertThat(t.p1.creatures.map { it.cardId }).contains("hyde")
    }

    @Test
    fun `velum and Hyde are archived when Hyde is in the discard pile`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("velum"); discard("hyde"); hand("dextre"); deck(*filler) }
            player2 { inPlay("groggins"); deck(*filler) }
        }
        s.fight("velum", "groggins")
        assertThat(s.p1.archives).containsExactlyInAnyOrder("velum", "hyde")
        assertThat(s.p1.creatures).isEmpty()
    }

    // ---- unnatural-selection
    @Test
    fun `unnatural selection needs no choice when each side has 3 or fewer creatures`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("flaxia"); inPlay("knoxx"); inPlay("lamindra"); hand("flaxia", "unnatural-selection"); deck(*filler) }
            player2 { inPlay("troll"); deck(*filler) }
        }
        val offered = s.chooses()
        s.play("unnatural-selection")
        assertThat(offered).isEmpty()
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p1.creatures).hasSize(3)
        assertThat(s.p2.creatures).hasSize(1)
    }

    @Test
    fun `unnatural selection destroys each friendly creature that was not chosen`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("flaxia"); inPlay("knoxx"); inPlay("lamindra"); inPlay("redlock"); hand("unnatural-selection"); deck(*filler) }
            player2 { inPlay("troll"); deck(*filler) }
        }
        val offered = s.chooses(listOf("flaxia", "knoxx", "lamindra"))
        s.play("unnatural-selection")
        assertThat(offered.single()).containsExactly("flaxia", "knoxx", "lamindra", "redlock")
        assertThat(s.p1.discard).contains("redlock")
        assertThat(s.p1.creatures).hasSize(3)
        assertThat(s.p2.creature("troll").damage).isEqualTo(0)
    }

    @Test
    fun `unnatural selection destroys each enemy creature that was not chosen`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("troll"); hand("unnatural-selection"); deck(*filler) }
            player2 { inPlay("flaxia"); inPlay("knoxx"); inPlay("lamindra"); inPlay("redlock"); deck(*filler) }
        }
        val offered = s.chooses(listOf("flaxia", "knoxx", "lamindra"))
        s.play("unnatural-selection")
        assertThat(offered.single()).containsExactly("flaxia", "knoxx", "lamindra", "redlock")
        assertThat(s.p2.discard).contains("redlock")
        assertThat(s.p2.creatures).hasSize(3)
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("troll")
    }

    @Test
    fun `unnatural selection chooses 3 friendly and 3 enemy creatures`() {
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("troll"); inPlay("krump"); inPlay("charette"); inPlay("gub"); inPlay("shooler"); hand("unnatural-selection"); deck(*filler) }
            player2 { inPlay("flaxia"); inPlay("knoxx"); inPlay("lamindra"); inPlay("redlock"); inPlay("dew-faerie"); deck(*filler) }
        }
        val offered = s.chooses(listOf("troll", "krump", "charette"), listOf("flaxia", "knoxx", "lamindra"))
        s.play("unnatural-selection")
        assertThat(offered).hasSize(2)
        assertThat(offered[0]).containsExactly("troll", "krump", "charette", "gub", "shooler")
        assertThat(offered[1]).containsExactly("flaxia", "knoxx", "lamindra", "redlock", "dew-faerie")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("troll", "krump", "charette")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactly("flaxia", "knoxx", "lamindra")
        assertThat(s.p1.discard).contains("shooler", "gub")
        assertThat(s.p2.discard).contains("redlock", "dew-faerie")
    }

    // ---- triumph
    private fun triumph(enemy: Boolean, vararg extra: String) = scenario {
        player1 {
            house(House.SAURIAN); amber(4); inPlay("lamindra"); inPlay("redlock"); inPlay("urchin"); inPlay("troll"); inPlay("krump")
            hand("triumph", *extra); deck(*filler)
        }
        player2 { amber(1); if (enemy) inPlay("shooler"); deck(*filler) }
    }

    @Test
    fun `triumph does nothing while there are enemy creatures`() {
        val s = triumph(true, "spartasaur", "saurus-rex")
        s.play("triumph")
        assertThat(s.p1.creatures.sumOf { it.capturedAmber }).isEqualTo(0)
        assertThat(s.p1.keys).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(5)
    }

    @Test
    fun `triumph exalts each friendly creature without forging when there are fewer than 6`() {
        val s = triumph(false, "spartasaur", "saurus-rex")
        s.play("triumph")
        assertThat(s.p1.creatures.map { it.capturedAmber }).containsOnly(1)
        assertThat(s.p1.keys).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(5)
    }

    @Test
    fun `triumph forges a key at no cost with 6 friendly creatures`() {
        val s = triumph(false, "spartasaur", "saurus-rex")
        s.play("spartasaur")
        s.play("triumph")
        assertThat(s.p1.creatures.map { it.capturedAmber }).containsOnly(1)
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(5)
    }

    @Test
    fun `triumph forges a key at no cost with more than 6 friendly creatures`() {
        val s = triumph(false, "spartasaur", "saurus-rex")
        s.play("spartasaur")
        s.play("saurus-rex")
        s.play("triumph")
        assertThat(s.p1.creatures).hasSize(7)
        assertThat(s.p1.creatures.map { it.capturedAmber }).containsOnly(1)
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(5)
    }

    // ---- the-quiet-anvil
    private fun anvil() = scenario {
        player1 { house(House.SHADOWS); amber(3); artifact("the-quiet-anvil"); inPlay("bad-penny"); deck(*filler) }
        player2 { amber(2); inPlay("krump"); deck(*filler) }
    }

    @Test
    fun `the quiet anvil cuts the key cost by 2 and destroys itself when its controller forges`() {
        val s = anvil()
        s.reap("bad-penny")
        assertThat(s.p1.amber).isEqualTo(4)
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        s.endTurn()
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(0)
        assertThat(s.p1.discard).contains("the-quiet-anvil")
    }

    @Test
    fun `the quiet anvil cuts the key cost for the opponent too`() {
        val s = anvil()
        s.reap("bad-penny")
        s.p2.amber = 4
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p1.discard).contains("the-quiet-anvil")
        s.chooseHouse(House.BROBNAR)
        s.endTurn()
        assertThat(s.p1.amber).isEqualTo(4)
        assertThat(s.p1.keys).isEqualTo(0)
    }

    // ---- symon
    private fun symon() = scenario {
        player1 { house(House.SHADOWS); amber(1); inPlay("flaxia"); inPlay("symon"); deck(*filler) }
        player2 { amber(4); inPlay("gub"); inPlay("krump"); deck(*filler) }
    }

    @Test
    fun `symon puts a defender that survived on top of its owner's deck`() {
        val s = symon()
        s.fight("symon", "krump")
        assertThat(s.p1.creature("symon").damage).isEqualTo(0)
        assertThat(s.p2.creatures.map { it.cardId }).doesNotContain("krump")
        assertThat(s.p2.library.first()).isEqualTo("krump")
    }

    @Test
    fun `symon leaves a destroyed defender in the discard pile`() {
        val s = symon()
        s.fight("symon", "gub")
        assertThat(s.p1.creature("symon").damage).isEqualTo(0)
        assertThat(s.p2.creatures.map { it.cardId }).doesNotContain("gub")
        assertThat(s.p2.discard).contains("gub")
    }

    // ---- the-golden-spiral. BLOCKED: the choice between reaping, fighting and an action (ours takes the best use).
    private fun spiral() = scenario {
        player1 { house(House.SAURIAN); inPlay("abond-the-armorsmith"); inPlay("flaxia"); inPlay("brutodon-auxiliary"); artifact("the-golden-spiral"); deck(*filler) }
        player2 { inPlay("lamindra"); deck(*filler) }
    }

    @Test
    fun `the golden spiral exalts a chosen friendly creature, readies and uses it`() {
        val s = spiral()
        s.reap("brutodon-auxiliary")
        val offered = s.picks("brutodon-auxiliary")
        s.useAbility("the-golden-spiral", "Exalt a friendly creature, then ready and use it")
        assertThat(offered.single()).containsExactlyInAnyOrder("abond-the-armorsmith", "flaxia", "brutodon-auxiliary")
        assertThat(s.p1.creature("brutodon-auxiliary").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("brutodon-auxiliary").exhausted).isTrue() // readied, then used
    }

    @Test
    fun `the golden spiral exalts and uses a ready creature`() {
        val s = spiral()
        s.picks("flaxia")
        s.useAbility("the-golden-spiral", "Exalt a friendly creature, then ready and use it")
        assertThat(s.p1.creature("flaxia").capturedAmber).isEqualTo(1)
        assertThat(s.p1.creature("flaxia").exhausted).isTrue()
    }

    // ---- senator-bracchus. BLOCKED: the amber-source prompts (ours spends creature amber by itself).
    private fun bracchus() = scenario {
        player1 { house(House.SAURIAN); amber(4); inPlay("senator-bracchus"); hand("grimlocus-dux", "senator-shrix"); deck(*filler) }
        player2 { inPlay("the-sting"); inPlay("lamindra"); hand("urchin"); deck(*filler) }
    }

    @Test
    fun `senator bracchus exalts itself when it reaps and its amber pays for a key`() {
        val s = bracchus()
        s.reap("senator-bracchus")
        assertThat(s.p1.creature("senator-bracchus").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(5)
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.endTurn()
        assertThat(s.p1.keys).isEqualTo(1)
    }

    @Test
    fun `senator bracchus does not let the opponent spend amber from their creature`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("senator-bracchus"); deck(*filler) }
            player2 { inPlay("lamindra"); deck(*filler) }
        }
        s.p2.creature("lamindra").capturedAmber = 8
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p2.creature("lamindra").capturedAmber).isEqualTo(8)
    }

    @Test
    fun `senator bracchus lets the key be paid with the amber on all friendly creatures`() {
        // The spec clicks 1 amber from each of three creatures (and leaves 2 in the pool); ours spends the creatures' amber
        // first, so the pool keeps more (3). The prompts themselves are not modelled.
        val s = bracchus()
        s.play("grimlocus-dux")
        s.play("senator-shrix")
        s.reap("senator-bracchus")
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.endTurn()
        assertThat(s.p1.keys).isEqualTo(1)
        assertThat(s.p1.creatures.sumOf { it.capturedAmber }).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(3)
    }
}
