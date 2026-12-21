package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ReapUse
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
 * keyteki specs of 03-WC, parity batch 25: Giant Gnawbill, Guji Dinosaur Hunter, Imperial Forge, Library of Polliasaurus,
 * Old Boomy, The Shadow Council, Zenzizenzizenzic, City Gates, Disruption Field and Greater Oxtet.
 */
class WcParityBatch25Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private fun PlayerState.board() = creatures.map { it.cardId }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    private fun Scenario.action(id: String) = useAbility(id, CoreCardLibrary.create().scriptFor(id).actionAbilities().single())

    private fun Scenario.canReap(creature: InPlayCard) = ActionGenerator(CoreCardLibrary.create()).generate(game)
        .filterIsInstance<UseCreatureAction>().any { it.instanceId == creature.instanceId && it.useType is ReapUse }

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

    private fun Scenario.chooses(vararg ids: String): MutableList<List<String>> {
        val left = ids.toMutableList()
        val offered = mutableListOf<List<String>>()
        game.cardChooser = { _, options ->
            offered += options.toList()
            left.removeFirstOrNull()?.let { listOf(options.indexOf(it)) }
        }
        return offered
    }

    // Giant Gnawbill

    private fun gnawbill() = scenario {
        player1 { house(House.UNTAMED); inPlay("giant-gnawbill"); hand("heart-of-the-forest", "nepenthe-seed"); deck(*filler) }
        player2 { artifact("quantum-fingertrap"); hand("mighty-tiger", "snufflegator", "inka-the-spider"); deck(*filler) }
    }

    @Test
    fun `giant gnawbill destroys nothing without an artifact of the chosen house`() {
        val s = gnawbill()
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        assertThat(s.p2.artifacts).hasSize(1)
    }

    @Test
    fun `giant gnawbill makes the chooser destroy an artifact of the house`() {
        val s = gnawbill()
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        assertThat(s.p2.artifacts).isEmpty()
    }

    @Test
    fun `giant gnawbill lets the chooser pick between artifacts`() {
        val s = gnawbill()
        s.play("nepenthe-seed")
        s.play("heart-of-the-forest")
        s.endTurn()
        val offered = s.chooses("nepenthe-seed")
        s.chooseHouse(House.UNTAMED)
        assertThat(offered.first()).containsExactlyInAnyOrder("nepenthe-seed", "heart-of-the-forest")
        assertThat(s.p1.artifacts.map { it.cardId }).containsExactly("heart-of-the-forest")
        assertThat(s.p1.discard).contains("nepenthe-seed")
    }

    // Guji Dinosaur Hunter

    private fun guji() = scenario {
        player1 { house(House.BROBNAR); inPlay("guji-dinosaur-hunter"); deck(*filler) }
        player2 { hand("raiding-knight"); inPlay("legatus-raptor"); inPlay("krump"); deck(*filler) }
    }.also { it.p1.amber = 1; it.p2.amber = 4 }

    @Test
    fun `guji deals 2 to a creature that is no dinosaur and has no amber`() {
        val s = guji()
        val offered = s.picks("krump")
        s.action("guji-dinosaur-hunter")
        assertThat(offered.first()).containsExactlyInAnyOrder("krump", "legatus-raptor", "guji-dinosaur-hunter")
        assertThat(s.p2.creature("krump").damage).isEqualTo(2)
    }

    @Test
    fun `guji deals 6 to a dinosaur`() {
        val s = guji()
        s.picks("legatus-raptor")
        s.action("guji-dinosaur-hunter")
        assertThat(s.p2.board()).doesNotContain("legatus-raptor")
    }

    @Test
    fun `guji deals 6 to a creature with amber on it`() {
        val s = guji()
        s.endTurn()
        s.chooseHouse(House.SANCTUM)
        s.play("raiding-knight")
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        s.picks("raiding-knight")
        s.action("guji-dinosaur-hunter")
        assertThat(s.p2.board()).doesNotContain("raiding-knight")
    }

    // Imperial Forge

    private fun forge(lamindra: Int, redlock: Int, troll: Int): Scenario {
        val s = scenario {
            player1 {
                house(House.SAURIAN); inPlay("lamindra", capturedAmber = lamindra); inPlay("redlock", capturedAmber = redlock)
                inPlay("urchin"); hand("imperial-forge")
            }
            player2 { inPlay("troll", capturedAmber = troll) }
        }
        s.p1.amber = 14
        s.play("imperial-forge")
        assertThat(s.p1.keys).isEqualTo(1)
        return s
    }

    @Test
    fun `imperial forge forges at 8 more`() {
        assertThat(forge(0, 0, 0).p1.amber).isEqualTo(1)
    }

    @Test
    fun `imperial forge is cheaper by the amber on friendly creatures`() {
        assertThat(forge(6, 4, 3).p1.amber).isEqualTo(11)
    }

    @Test
    fun `imperial forge can cost nothing`() {
        assertThat(forge(7, 13, 3).p1.amber).isEqualTo(15)
    }

    // Library of Polliasaurus

    @Test
    fun `library of polliasaurus does nothing without amber on friendly creatures`() {
        val s = scenario {
            player1 { house(House.SAURIAN); artifact("library-of-polliasaurus"); hand("questor-jarta") }
            player2 { amber(4) }
        }
        s.p1.amber = 1
        s.action("library-of-polliasaurus")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `library of polliasaurus does nothing with a creature that has no amber`() {
        val s = scenario {
            player1 { house(House.SAURIAN); artifact("library-of-polliasaurus"); hand("questor-jarta") }
            player2 { amber(4) }
        }
        s.p1.amber = 1
        s.play("questor-jarta")
        s.action("library-of-polliasaurus")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `library of polliasaurus moves 1 amber from a friendly creature`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("questor-jarta", capturedAmber = 2); inPlay("lamindra"); artifact("library-of-polliasaurus") }
            player2 { amber(4); inPlay("shooler", capturedAmber = 2); inPlay("gub") }
        }
        s.p1.amber = 1
        val offered = s.picks("questor-jarta")
        s.action("library-of-polliasaurus")
        assertThat(offered.first()).containsExactly("questor-jarta")
        assertThat(s.p1.creature("questor-jarta").capturedAmber).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(2)
    }

    // Old Boomy

    private fun boomy(vararg top: String): Scenario {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("old-boomy"); hand("blood-of-titans"); deck(*top) }
        }
        s.play("blood-of-titans", target = s.p1.creature("old-boomy").instanceId)
        return s
    }

    @Test
    fun `old boomy takes 2 damage for a Brobnar card`() {
        val s = boomy("troll", "dextre")
        s.reap("old-boomy")
        assertThat(s.p1.creature("old-boomy").damage).isEqualTo(2)
        assertThat(s.p1.archives).containsExactly("troll")
    }

    @Test
    fun `old boomy may stop after a card of another house`() {
        val s = boomy("batdrone", "dextre", "troll")
        s.confirms(true, false)
        s.reap("old-boomy")
        assertThat(s.p1.creature("old-boomy").damage).isEqualTo(0)
        assertThat(s.p1.archives).containsExactly("batdrone", "dextre")
        assertThat(s.p1.library.first()).isEqualTo("troll")
    }

    @Test
    fun `old boomy keeps revealing until a Brobnar card`() {
        val s = boomy("batdrone", "dextre", "troll")
        s.confirms(true, true)
        s.reap("old-boomy")
        assertThat(s.p1.creature("old-boomy").damage).isEqualTo(2)
        assertThat(s.p1.archives).containsExactly("batdrone", "dextre", "troll")
    }

    // The Shadow Council

    private fun council() = scenario {
        player1 { house(House.SHADOWS); inPlay("the-shadow-council"); hand("silvertooth", "nexus") }
        player2 { amber(6); inPlay("zorg") }
    }.also { it.chooseHouse(House.SHADOWS) }

    private fun Scenario.councilActions(): List<Any> {
        val id = p1.creature("the-shadow-council").instanceId
        return ActionGenerator(CoreCardLibrary.create()).generate(game).filterIsInstance<UseCreatureAction>()
            .filter { it.instanceId == id && it.useType is ActionAbilityUse }.map { it.useType }
    }

    @Test
    fun `the shadow council steals 2 in the center`() {
        val s = council()
        val use = s.councilActions().single() as ActionAbilityUse
        s.useAbility("the-shadow-council", use.abilityId)
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(4)
    }

    @Test
    fun `the shadow council has no action off center`() {
        val s = council()
        s.play("silvertooth")
        assertThat(s.councilActions()).isEmpty()
    }

    @Test
    fun `the shadow council is in the center again with a creature on each side`() {
        val s = council()
        s.play("silvertooth")
        s.play("nexus", flank = 0)
        val use = s.councilActions().single() as ActionAbilityUse
        s.useAbility("the-shadow-council", use.abilityId)
        assertThat(s.p1.amber).isEqualTo(2)
    }

    // Zenzizenzizenzic

    private fun zenzi() = scenario {
        player1 {
            house(House.LOGOS); inPlay("zenzizenzizenzic")
            hand("archimedes", "hexpion", "pip-pip", "professor-sutterkin", "brain-eater", "research-smoko"); deck(*filler)
        }
        player2 { inPlay("zorg") }
    }

    @Test
    fun `zenzizenzizenzic draws 2 more in the center`() {
        val s = zenzi()
        s.endTurn()
        assertThat(s.p1.hand).hasSize(8)
    }

    @Test
    fun `zenzizenzizenzic draws no more off center`() {
        val s = zenzi()
        s.play("archimedes")
        s.endTurn()
        assertThat(s.p1.hand).hasSize(6)
    }

    @Test
    fun `zenzizenzizenzic is centered between two creatures`() {
        val s = zenzi()
        s.play("archimedes")
        s.play("hexpion", flank = 0)
        s.endTurn()
        assertThat(s.p1.hand).hasSize(8)
    }

    // City Gates

    private fun gates(vararg hand: String, opponent: Int = 2) = scenario {
        player1 { house(House.SAURIAN); hand(*hand); artifact("city-gates") }
        player2 { amber(opponent) }
    }

    @Test
    fun `city gates captures 1`() {
        val s = gates("brutodon-auxiliary")
        s.play("brutodon-auxiliary")
        s.action("city-gates")
        assertThat(s.p2.amber).isEqualTo(1)
        assertThat(s.p1.creature("brutodon-auxiliary").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `city gates captures 2 on a dinosaur`() {
        val s = gates("legatus-raptor")
        s.play("legatus-raptor")
        s.action("city-gates")
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p1.creature("legatus-raptor").capturedAmber).isEqualTo(2)
    }

    @Test
    fun `city gates does nothing without creatures`() {
        val s = gates("brutodon-auxiliary")
        s.action("city-gates")
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `city gates captures nothing from an empty pool`() {
        val s = gates("brutodon-auxiliary", opponent = 0)
        s.play("brutodon-auxiliary")
        s.action("city-gates")
        assertThat(s.p1.creature("brutodon-auxiliary").capturedAmber).isEqualTo(0)
    }

    // Disruption Field

    private fun field(): Scenario {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("doctor-driscoll"); hand("disruption-field"); deck(*filler) }
            player2 { inPlay("lamindra"); inPlay("krump"); inPlay("troll"); deck(*filler) }
        }
        s.play("disruption-field", target = s.p1.creature("doctor-driscoll").instanceId)
        return s
    }

    private fun Scenario.disruption() = p1.creature("doctor-driscoll").upgrades.single().counters["disruption"] ?: 0

    @Test
    fun `disruption field raises the opponent's key cost per counter`() {
        val s = field()
        s.p1.creature("doctor-driscoll").upgrades.single().counters["disruption"] = 2
        s.p2.amber = 9
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `disruption field gets a counter on reap`() {
        val s = field()
        s.reap("doctor-driscoll")
        assertThat(s.disruption()).isEqualTo(1)
    }

    @Test
    fun `disruption field gets a counter on fight`() {
        val s = field()
        s.fight("doctor-driscoll", "lamindra")
        assertThat(s.disruption()).isEqualTo(1)
    }

    @Test
    fun `disruption field leaves with its host`() {
        val s = field()
        s.p1.creature("doctor-driscoll").upgrades.single().counters["disruption"] = 3
        s.fight("doctor-driscoll", "troll")
        assertThat(s.p2.creature("troll").damage).isEqualTo(3)
        assertThat(s.p1.discard).contains("doctor-driscoll", "disruption-field")
    }

    // Greater Oxtet

    private fun oxtet() = scenario {
        player1 { house(House.DIS); inPlay("greater-oxtet"); hand("troll", "valdr", "shaffles"); deck(*filler) }
        player2 { inPlay("batdrone"); hand("malison"); deck(*filler) }
    }

    @Test
    fun `greater oxtet purges a chosen card and gets two counters`() {
        val s = oxtet()
        val offered = s.chooses("valdr")
        s.endTurn()
        assertThat(offered.first()).containsExactlyInAnyOrder("troll", "valdr", "shaffles")
        assertThat(s.p1.purged).containsExactly("valdr")
        assertThat(s.p1.creature("greater-oxtet").powerCounters).isEqualTo(2)
    }

    @Test
    fun `greater oxtet gets no counters with an empty hand`() {
        val s = oxtet()
        s.p1.hand.clear()
        s.endTurn()
        assertThat(s.p1.creature("greater-oxtet").powerCounters).isEqualTo(0)
    }
}
