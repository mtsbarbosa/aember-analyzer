package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ReapUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 28: Orb of Wonder, the four Plants, Dexus, General Order 24, Kaloch Stonefather, Sinestra and
 * Saurus Rex. */
class WcParityBatch28Test {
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

    private fun Scenario.nextTurnOf(house: House) {
        endTurn()
        chooseHouse(house)
    }

    // Orb of Wonder

    @Test
    fun `orb of wonder is destroyed to fetch a card from the deck`() {
        val s = scenario {
            player1 { house(House.BROBNAR); artifact("orb-of-wonder"); hand("grenade-snib", "lamindra"); deck("redlock", "krump", "troll", "murkens") }
            player2 { hand("bulwark", "gub", "shooler") }
        }
        var offered = emptyList<String>()
        s.game.cardChooser = { _, options -> offered = options.toList(); listOf(options.indexOf("murkens")) }
        s.action("orb-of-wonder")
        assertThat(offered).containsExactlyInAnyOrder("redlock", "krump", "troll", "murkens")
        assertThat(s.p1.discard).contains("orb-of-wonder")
        assertThat(s.p1.hand).contains("murkens")
        assertThat(s.p1.library).hasSize(3)
    }

    // Plants

    private fun plantGame(plant: String, other: String, opposing: String) = scenario {
        player1 { house(House.SHADOWS); inPlay("troll"); hand(plant, other); deck(*filler) }
        player2 { inPlay("lamindra"); hand(opposing, "collar-of-subordination"); deck(*filler) }
    }.also { s -> s.play(plant, house = House.SHADOWS) }

    private fun plantPays(plant: String, house: House, other: String, opposing: String) {
        val s = plantGame(plant, other, opposing)
        s.nextTurnOf(house)
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(0)
        s.nextTurnOf(house)
        assertThat(s.p1.amber).isEqualTo(2)

        val quiet = plantGame(plant, other, opposing)
        quiet.nextTurnOf(House.DIS)
        quiet.nextTurnOf(House.SHADOWS)
        assertThat(quiet.p1.amber).isEqualTo(0)

        val taken = plantGame(plant, other, opposing)
        taken.nextTurnOf(House.DIS)
        taken.play("collar-of-subordination", target = taken.p1.creature(plant).instanceId)
        taken.nextTurnOf(house)
        assertThat(taken.p1.amber).isEqualTo(0)
        assertThat(taken.p2.amber).isEqualTo(1)
        taken.nextTurnOf(house)
        assertThat(taken.p2.amber).isEqualTo(2)
    }

    @Test
    fun `brobnar plant pays its controller`() = plantPays("brobnar-plant", House.BROBNAR, "valdr", "krump")

    @Test
    fun `saurian plant pays its controller`() = plantPays("saurian-plant", House.SAURIAN, "imperium", "axiom-of-grisk")

    @Test
    fun `star alliance plant pays its controller`() = plantPays("star-alliance-plant", House.STAR_ALLIANCE, "force-field", "medic-ingram")

    @Test
    fun `untamed plant pays its controller`() = plantPays("untamed-plant", House.UNTAMED, "dharna", "knoxx")

    // Dexus and Sinestra

    private fun flankTax(id: String, line: List<String>) = scenario {
        player1 { house(House.DIS); hand("dust-imp", "beasts--bane", "lash-of-broken-dreams"); line.forEach { if (it == "gebuk") inPlay(it) else artifact(it) }; deck("niffle-ape") }
        player2 { inPlay(id); inPlay("brain-eater") }
    }.also { it.p1.amber = 3 }

    private val dexusLine = listOf("lifeward", "grabber-jammer", "gebuk", "lifeward")
    private val sinestraLine = listOf("lifeward", "gebuk", "grabber-jammer", "lifeward")

    @Test
    fun `dexus taxes a creature played on the right flank`() {
        val s = flankTax("dexus", dexusLine)
        s.play("dust-imp")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(flankTax("dexus", dexusLine).also { it.play("dust-imp", flank = 0) }.p1.amber).isEqualTo(3)
        assertThat(flankTax("dexus", dexusLine).also { it.play("lash-of-broken-dreams") }.p1.amber).isEqualTo(3)
    }

    @Test
    fun `sinestra taxes a creature played on the left flank`() {
        val s = flankTax("sinestra", sinestraLine)
        s.play("dust-imp", flank = 0)
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(flankTax("sinestra", sinestraLine).also { it.play("dust-imp") }.p1.amber).isEqualTo(3)
        assertThat(flankTax("sinestra", sinestraLine).also { it.play("lash-of-broken-dreams") }.p1.amber).isEqualTo(3)
    }

    @Test
    fun `a creature put into play is not taxed`() {
        listOf("dexus" to dexusLine, "sinestra" to sinestraLine).forEach { (id, line) ->
            val s = flankTax(id, line)
            s.picks("gebuk")
            s.play("beasts--bane")
            assertThat(s.p1.board()).containsExactly("niffle-ape")
            assertThat(s.p1.amber).isEqualTo(4)
        }
    }

    @Test
    fun `a lone creature is on both flanks`() {
        listOf("dexus", "sinestra").forEach { id ->
            val s = flankTax(id, listOf("lifeward", "lifeward"))
            s.play("dust-imp")
            assertThat(s.p1.amber).isEqualTo(2)
        }
    }

    // General Order 24

    @Test
    fun `general order 24 is destroyed when the player of the turn has no creatures`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("navigator-ali"); hand("general-order-24"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.play("general-order-24")
        s.endTurn()
        assertThat(s.p1.artifacts).isEmpty()
    }

    @Test
    fun `general order 24 makes each player choose a house to lose`() {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); inPlay("captain-val-jericho"); inPlay("navigator-ali"); hand("general-order-24"); deck(*filler) }
            player2 { inPlay("bad-penny"); inPlay("umbra"); inPlay("eyegor"); deck(*filler) }
        }
        val offered = s.picks("bad-penny", "captain-val-jericho")
        s.play("general-order-24")
        s.endTurn()
        assertThat(offered[0]).containsExactlyInAnyOrder("bad-penny", "umbra", "eyegor")
        assertThat(s.p2.board()).containsExactly("eyegor")
        s.chooseHouse(House.SHADOWS)
        s.endTurn()
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p2.board()).containsExactly("eyegor")
        assertThat(s.p1.artifacts.map { it.cardId }).containsExactly("general-order-24")
    }

    // Kaloch Stonefather

    @Test
    fun `kaloch gives skirmish only while in the center`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("kaloch-stonefather"); hand("groke", "bingle-bangbang", "brammo", "cowfyne") }
            player2 { inPlay("zorg") }
        }
        fun skirmishers() = s.p1.creatures.filter { it.hasKeyword(Keyword.SKIRMISH) }.map { it.cardId }
        s.play("groke")
        assertThat(skirmishers()).isEmpty()
        s.play("bingle-bangbang", flank = 0)
        assertThat(skirmishers()).hasSize(3)
        s.play("brammo")
        assertThat(skirmishers()).isEmpty()
        s.play("cowfyne", flank = 0)
        assertThat(skirmishers()).hasSize(5)
    }

    // Saurus Rex

    private fun rex() = scenario {
        player1 { house(House.SAURIAN); inPlay("shadow-self"); inPlay("saurus-rex"); inPlay("troll"); hand("legatus-raptor"); deck("urchin", "gargantodon") }
        player2 { inPlay("dextre") }
    }

    @Test
    fun `saurus rex exalts and fetches a Saurian card from the center`() {
        val s = rex()
        var offered = emptyList<String>()
        s.game.cardChooser = { _, options -> offered = options.toList(); emptyList() }
        s.reap("saurus-rex")
        assertThat(s.p1.creature("saurus-rex").capturedAmber).isEqualTo(1)
        assertThat(offered).containsExactly("gargantodon")
        assertThat(s.p1.hand).doesNotContain("gargantodon")
        assertThat(rex().also { it.reap("saurus-rex") }.p1.hand).contains("gargantodon")
    }

    @Test
    fun `saurus rex may decline, and does nothing off center`() {
        val s = rex()
        s.confirms(false)
        s.reap("saurus-rex")
        assertThat(s.p1.creature("saurus-rex").capturedAmber).isEqualTo(0)
        assertThat(s.p1.hand).doesNotContain("gargantodon")
        val off = rex()
        off.play("legatus-raptor")
        off.reap("saurus-rex")
        assertThat(off.p1.creature("saurus-rex").capturedAmber).isEqualTo(0)
    }
}
