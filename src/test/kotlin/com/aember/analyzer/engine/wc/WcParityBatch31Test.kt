package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ChooseHouseAction
import com.aember.analyzer.domain.engine.action.ReapUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.domain.engine.model.keywordValue
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * Parity batch 31: Snag's Mirror (keyteki spec) and seven cards keyteki has no spec for, tested against their card files and text:
 * Brutodon Auxiliary, CNDL-E Unit, Ember Tracker, Lieutenant Khrkhar, Sköll, Universal Recycle Bin, Xenos Bloodshadow.
 */
class WcParityBatch31Test {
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

    private fun Scenario.p1Creature(id: String) = p1.creature(id)
    private fun Scenario.p2Creature(id: String) = p2.creature(id)

    private fun Scenario.houses() = ActionGenerator(CoreCardLibrary.create()).generate(game)
        .filterIsInstance<ChooseHouseAction>().map { it.house }

    // Snag's Mirror

    private fun mirror() = scenario {
        player1 { house(House.DIS, House.LOGOS, House.BROBNAR); artifact("snag-s-mirror"); inPlay("krump"); inPlay("professor-sutterkin"); deck(*filler) }
        player2 { house(House.BROBNAR, House.LOGOS, House.UNTAMED); inPlay("troll"); inPlay("brain-eater"); deck(*filler) }
    }.also { s ->
        s.chooseHouse(House.DIS)
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        s.endTurn()
    }

    @Test
    fun `snag's mirror stops the next player choosing the same house, both ways`() {
        val s = mirror()
        assertThat(s.houses()).contains(House.LOGOS).doesNotContain(House.BROBNAR)
        s.chooseHouse(House.LOGOS)
        s.endTurn()
        assertThat(s.houses()).contains(House.BROBNAR, House.UNTAMED).doesNotContain(House.LOGOS)
    }

    @Test
    fun `a restriction already set outlives the mirror, and no new one is made`() {
        val s = mirror()
        s.chooseHouse(House.LOGOS)
        s.p1.discard.add(s.p1.artifacts.removeAt(0).cardId)
        s.endTurn()
        assertThat(s.houses()).doesNotContain(House.LOGOS)
        s.chooseHouse(House.BROBNAR)
        s.endTurn()
        assertThat(s.houses()).contains(House.LOGOS, House.BROBNAR)
    }

    // Keyword creatures

    private fun fightInto(defender: String, attacker: String = "troll") = scenario {
        player1 { house(House.BROBNAR); inPlay(attacker); deck(*filler) }
        player2 { inPlay(defender); inPlay("dust-pixie"); deck(*filler) }
    }.also { it.chooseHouse(House.BROBNAR) }

    @Test
    fun `brutodon auxiliary and lieutenant khrkhar taunt and are hazardous`() {
        for ((id, hazard) in listOf("brutodon-auxiliary" to 2, "lieutenant-khrkhar" to 3)) {
            val s = fightInto(id)
            val it = s.p2Creature(id)
            assertThat(it.hasKeyword(Keyword.TAUNT)).isTrue()
            assertThat(it.keywordValue(Keyword.HAZARDOUS)).isEqualTo(hazard)
            val attacker = s.p1Creature("troll")
            s.fight("troll", id)
            assertThat(attacker.damage).describedAs(id).isGreaterThanOrEqualTo(minOf(attacker.power, hazard + it.power - 1))
        }
    }

    @Test
    fun `xenos bloodshadow kills an attacker with its hazard`() {
        val s = fightInto("xenos-bloodshadow", attacker = "bumpsy")
        val it = s.p2Creature("xenos-bloodshadow")
        listOf(Keyword.ELUSIVE, Keyword.HAZARDOUS, Keyword.POISON, Keyword.SKIRMISH).forEach { k -> assertThat(it.hasKeyword(k)).isTrue() }
        s.fight("bumpsy", "xenos-bloodshadow")
        assertThat(s.p1.discard).contains("bumpsy")
        assertThat(it.damage).isEqualTo(0)
    }

    // CNDL-E Unit

    @Test
    fun `cndle unit draws when an enemy reaps and captures with its action`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("cndle-unit"); deck(*filler) }
            player2 { amber(2); inPlay("troll"); deck(*filler) }
        }
        s.chooseHouse(House.LOGOS)
        s.action("cndle-unit")
        assertThat(s.p1Creature("cndle-unit").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(1)
        s.endTurn()
        val before = s.p1.hand.size
        s.chooseHouse(House.BROBNAR)
        s.reap("troll")
        assertThat(s.p1.hand).hasSize(before + 1)
    }

    // Ember Tracker

    @Test
    fun `ember tracker deals 2 through armor to enemy creatures with amber only`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("mbertracker"); inPlay("troll", capturedAmber = 1); deck(*filler) }
            player2 { inPlay("bulwark", capturedAmber = 1); inPlay("krump"); deck(*filler) }
        }
        s.chooseHouse(House.STAR_ALLIANCE)
        s.play("mbertracker", house = House.STAR_ALLIANCE)
        assertThat(s.p2Creature("bulwark").damage).isEqualTo(2)
        assertThat(s.p2Creature("krump").damage).isEqualTo(0)
        assertThat(s.p1Creature("troll").damage).isEqualTo(0)
    }

    // Sköll

    private fun skoll(victim: String, warded: Boolean = false) = scenario {
        player1 { house(House.BROBNAR); inPlay("skll"); inPlay("troll"); deck(*filler) }
        player2 { inPlay(victim); deck(*filler) }
    }.also { s ->
        s.chooseHouse(House.BROBNAR)
        s.p2.creatures.single().ward = warded
    }

    @Test
    fun `skoll gives a chosen friendly creature a counter when its assault destroys`() {
        val s = skoll("dust-pixie")
        val power = s.p1Creature("troll").power
        s.picks("troll")
        s.fight("skll", "dust-pixie")
        assertThat(s.p1Creature("troll").power).isEqualTo(power + 1)
    }

    @Test
    fun `skoll gets nothing when a ward saves the victim or the fight itself kills`() {
        listOf("dust-pixie" to true, "charette" to false).forEach { (victim, warded) ->
            val s = skoll(victim, warded)
            val power = s.p1Creature("troll").power
            s.fight("skll", victim)
            assertThat(s.p1Creature("troll").power).describedAs(victim).isEqualTo(power)
        }
    }

    // Universal Recycle Bin

    @Test
    fun `universal recycle bin archives the chosen purged card`() {
        val s = scenario {
            player1 { house(House.LOGOS); artifact("universal-recycle-bin"); purged("troll", "krump"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.chooseHouse(House.LOGOS)
        s.game.cardChooser = { _, options -> listOf(options.indexOf("krump")) }
        s.action("universal-recycle-bin")
        assertThat(s.p1.archives).containsExactly("krump")
        assertThat(s.p1.purged).containsExactly("troll")
    }

    @Test
    fun `universal recycle bin does nothing with nothing purged`() {
        val s = scenario {
            player1 { house(House.LOGOS); artifact("universal-recycle-bin"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.chooseHouse(House.LOGOS)
        s.action("universal-recycle-bin")
        assertThat(s.p1.archives).isEmpty()
    }
}
