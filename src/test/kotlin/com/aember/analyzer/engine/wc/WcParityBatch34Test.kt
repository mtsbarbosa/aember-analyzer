package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.dsl.AnyCreature
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ActionGenerator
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
 * keyteki specs of 03-WC, parity batch 34: Lateral Shift, Book of leQ, Ghostform, Nizak, Infomancer, Memolith.
 * LATER-SET (docs/fidelity/wc-later-set-notes.md): Lateral Shift with Befuddle; Book of leQ's house pips.
 */
class WcParityBatch34Test {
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

    private fun Scenario.cards(vararg ids: String) {
        val queue = ids.toMutableList()
        game.cardChooser = { _, options -> listOf(options.indexOf(queue.removeAt(0))) }
    }

    // Lateral Shift

    private fun shift(spyyyder: Boolean = true) = scenario {
        player1 { house(House.BROBNAR); amber(2); hand("lateral-shift", "murkens", "troll"); deck(*filler) }
        player2 {
            amber(6); if (spyyyder) inPlay("spyyyder"); deck(*filler)
            hand("bulwark", "shooler", "gorm-of-omm", "gateway-to-dis", "virtuous-works", "armageddon-cloak", "collar-of-subordination")
        }
    }.also { it.chooseHouse(House.BROBNAR) }

    private fun Scenario.shiftOptions(pickId: String): List<String> {
        var offered = emptyList<String>()
        game.cardChooser = { _, options -> offered = options; listOf(options.indexOf(pickId)) }
        play("lateral-shift", house = House.BROBNAR)
        return offered
    }

    @Test
    fun `lateral shift plays a creature from the opponent's hand as ours`() {
        val s = shift()
        val offered = s.shiftOptions("shooler")
        assertThat(offered).contains("bulwark", "shooler").doesNotContain("murkens", "troll")
        assertThat(s.p1.creatures.map { it.cardId }).contains("shooler")
        assertThat(s.p2.creatures.map { it.cardId }).doesNotContain("shooler")
        assertThat(s.p1.amber to s.p2.amber).isEqualTo(3 to 5)
    }

    @Test
    fun `lateral shift plays an artifact`() {
        val s = shift()
        s.shiftOptions("gorm-of-omm")
        assertThat(s.p1.artifacts.map { it.cardId }).contains("gorm-of-omm")
        assertThat(s.p2.artifacts).isEmpty()
    }

    @Test
    fun `an action played from their hand goes to their discard pile`() {
        val s = shift()
        s.shiftOptions("virtuous-works")
        assertThat(s.p1.amber).isEqualTo(5)
        assertThat(s.p1.discard).contains("lateral-shift").doesNotContain("virtuous-works")
        assertThat(s.p2.discard).contains("virtuous-works")
    }

    @Test
    fun `an upgrade needs a creature in play`() {
        val none = shift(spyyyder = false).shiftOptions("bulwark")
        assertThat(none).doesNotContain("armageddon-cloak", "collar-of-subordination")

        val s = shift(spyyyder = false)
        s.play("troll")
        s.picks("troll")
        val offered = s.shiftOptions("armageddon-cloak")
        assertThat(offered).contains("armageddon-cloak", "collar-of-subordination")
        val upgrade = s.p1Creature("troll").upgrades.single()
        assertThat(upgrade.controllerIndex).isEqualTo(0)
        assertThat(upgrade.ownerIndex).isEqualTo(1)
    }

    @Test
    fun `their collar takes control of their creature for us`() {
        val s = shift()
        s.picks("spyyyder")
        s.shiftOptions("collar-of-subordination")
        assertThat(s.p1Creature("spyyyder").upgrades.single().cardId).isEqualTo("collar-of-subordination")
    }

    // Book of leQ

    private fun book(vararg deck: String) = scenario {
        player1 { house(House.STAR_ALLIANCE); amber(4); artifact("book-of-leq"); inPlay("groggins"); hand("troll", "krump", "batdrone"); deck(*deck) }
        player2 { inPlay("dextre"); hand("foggify"); deck(*filler) }
    }.also { it.chooseHouse(House.STAR_ALLIANCE) }

    @Test
    fun `book of leq makes the top card's house the active house`() {
        val s = book("troll", "krump")
        s.action("book-of-leq")
        assertThat(s.p1.activeHouse).isEqualTo(House.BROBNAR)
        assertThat(s.game.endPhaseRightNow).isFalse()
        assertThat(s.p1.library.first()).isEqualTo("troll")
        s.play("krump")
        s.reap("groggins")
    }

    @Test
    fun `book of leq ends the turn without readying or drawing on a star alliance card or an empty deck`() {
        for (deck in listOf(listOf("armsmaster-molina"), emptyList())) {
            val s = book(*deck.toTypedArray())
            val hand = s.p1.hand.size
            s.action("book-of-leq")
            assertThat(s.game.endPhaseRightNow).describedAs("$deck").isTrue()
            s.endTurn()
            assertThat(s.game.activePlayerIndex).isEqualTo(1)
            assertThat(s.p1.artifacts.single().exhausted).isTrue()
            assertThat(s.p1.hand).hasSize(hand)
            s.chooseHouse(House.LOGOS)
            s.play("foggify")
            s.endTurn()
            assertThat(s.game.activePlayerIndex).isEqualTo(0)
            assertThat(s.game.skipReadyAndDraw).isFalse()
        }
    }

    // Ghostform

    @Test
    fun `ghostform makes its creature invulnerable`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("urchin"); hand("ghostform"); deck(*filler) }
            player2 { inPlay("snufflegator"); inPlay("inka-the-spider"); hand("mighty-tiger"); deck(*filler) }
        }
        s.chooseHouse(House.BROBNAR)
        s.play("ghostform", target = s.p1Creature("urchin").instanceId, house = House.BROBNAR)
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        val urchin = s.p1Creature("urchin")
        s.play("mighty-tiger")
        assertThat(urchin.damage).isEqualTo(0)
        assertThat(s.p1.creatures).contains(urchin)
    }

    @Test
    fun `ghostform archives itself when its creature reaps`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll"); hand("ghostform"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.chooseHouse(House.BROBNAR)
        s.play("ghostform", target = s.p1Creature("troll").instanceId)
        s.reap("troll")
        assertThat(s.p1.archives).containsExactly("ghostform")
        assertThat(s.p1Creature("troll").upgrades).isEmpty()
    }

    // Nizak

    @Test
    fun `nizak takes no damage fighting and returns what it destroys`() {
        val s = scenario {
            player1 { house(House.DIS, House.BROBNAR); inPlay("nizak-the-forgotten"); inPlay("troll"); deck(*filler) }
            player2 { inPlay("mother"); deck(*filler) }
        }
        val house = s.p1Creature("nizak-the-forgotten").house
        s.chooseHouse(house)
        s.fight("nizak-the-forgotten", "mother")
        val nizak = s.p1Creature("nizak-the-forgotten")
        assertThat(nizak.damage).isEqualTo(0)
        assertThat(nizak.fightInvulnerable).isFalse()
        assertThat(s.p2.hand).contains("mother")
        assertThat(s.p2.discard).doesNotContain("mother")
    }

    @Test
    fun `nizak also returns an attacker it destroys`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("urchin"); deck(*filler) }
            player2 { inPlay("nizak-the-forgotten"); deck(*filler) }
        }
        s.chooseHouse(House.SHADOWS)
        s.fight("urchin", "nizak-the-forgotten")
        assertThat(s.p1.hand).contains("urchin")
        assertThat(s.p2Creature("nizak-the-forgotten").damage).isEqualTo(0)
    }

    // Infomancer and Memolith

    private fun graftBoard(house: House, memolith: Boolean, vararg hand: String) = scenario {
        player1 {
            house(house); inPlay("krump"); inPlay("groggins"); hand(*hand); deck(*filler)
            if (memolith) artifact("memolith")
        }
        player2 { inPlay("panpaca-anga"); inPlay("flaxia"); inPlay("tantadlin"); inPlay("bigtwig"); deck(*filler) }
        chooseTargets { rule(AnyCreature::class.java) { game, _ -> listOf(game.players[1].creatures.single { it.cardId == "tantadlin" }) } }
    }.also { it.chooseHouse(house) }

    private fun Scenario.assertPounded() {
        assertThat(p2Creature("tantadlin").damage).isEqualTo(2)
        assertThat(p2Creature("flaxia").damage).isEqualTo(1)
        assertThat(p2Creature("bigtwig").damage).isEqualTo(1)
    }

    @Test
    fun `infomancer grafts an action card and nothing without one`() {
        val none = graftBoard(House.BROBNAR, false, "infomancer", "troll", "autocannon")
        none.play("infomancer")
        assertThat(none.p1Creature("infomancer").beneathCardIds).isEmpty()

        val s = graftBoard(House.BROBNAR, false, "infomancer", "pound", "troll", "anger")
        var offered = emptyList<String>()
        s.game.cardChooser = { _, options -> offered = options; listOf(options.indexOf("pound")) }
        s.play("infomancer")
        assertThat(offered).containsExactlyInAnyOrder("pound", "anger")
        assertThat(s.p1Creature("infomancer").beneathCardIds).containsExactly("0:pound")
        assertThat(s.p1.hand).doesNotContain("pound")

        s.p1Creature("infomancer").exhausted = false
        s.reap("infomancer")
        assertThat(offered).containsExactly("pound")
        s.assertPounded()
        assertThat(s.p1Creature("infomancer").beneathCardIds).containsExactly("0:pound")
    }

    @Test
    fun `memolith does nothing without an action card`() {
        val s = graftBoard(House.BROBNAR, true, "troll", "autocannon")
        s.action("memolith")
        assertThat(s.p1.artifacts.single().beneathCardIds).isEmpty()
    }

    @Test
    fun `memolith grafts and then triggers only its own grafted cards`() {
        val s = graftBoard(House.BROBNAR, true, "pound", "anger", "infomancer")
        val memolith = s.p1.artifacts.single()
        s.cards("anger")
        s.play("infomancer")
        var offered = emptyList<String>()
        s.game.cardChooser = { _, options -> offered = options; listOf(options.indexOf("pound")) }
        s.action("memolith")
        assertThat(offered).containsExactly("pound")
        assertThat(memolith.beneathCardIds).containsExactly("0:pound")
        memolith.exhausted = false
        s.action("memolith")
        assertThat(offered).containsExactly("pound")
        s.assertPounded()
    }

    @Test
    fun `cards grafted onto memolith go to their owner's discard when it leaves play`() {
        val s = scenario {
            player1 { house(House.LOGOS); artifact("memolith"); hand("pound", "tachyon-pulse"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.chooseHouse(House.LOGOS)
        s.action("memolith")
        s.play("tachyon-pulse", house = House.STAR_ALLIANCE)
        assertThat(s.p1.artifacts).isEmpty()
        assertThat(s.p1.discard).contains("memolith", "pound")
    }

    @Test
    fun `an opponent can use our memolith and graft their own card`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("remote-access", "labwork", "dextre"); deck(*filler) }
            player2 { artifact("memolith"); inPlay("troll"); hand("pound"); deck(*filler) }
        }
        s.chooseHouse(House.LOGOS)
        var offered = emptyList<String>()
        s.game.cardChooser = { _, options -> offered = options; listOf(options.indexOf("labwork")) }
        s.play("remote-access")
        val memolith = s.p2.artifacts.single()
        assertThat(offered).containsExactly("labwork")
        assertThat(memolith.beneathCardIds).containsExactly("0:labwork")
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        memolith.exhausted = false
        s.game.cardChooser = { _, options -> offered = options; listOf(options.indexOf("pound")) }
        s.action("memolith")
        assertThat(offered).containsExactlyInAnyOrder("pound", "labwork")
        assertThat(memolith.beneathCardIds).containsExactlyInAnyOrder("0:labwork", "1:pound")
    }

    @Test
    fun `a card shuffled into a deck still hears that it left play`() {
        // Magda the Rat: "Leaves Play: your opponent steals 2A."
        val s = scenario {
            player1 { house(House.UNTAMED); amber(3); inPlay("magda-the-rat"); hand("lost-in-the-woods"); deck(*filler) }
            player2 { inPlay("troll"); deck(*filler) }
        }
        s.chooseHouse(House.UNTAMED)
        s.play("lost-in-the-woods", house = House.UNTAMED)
        assertThat(s.p1.creatures).isEmpty()
        assertThat(s.p1.amber to s.p2.amber).isEqualTo(2 to 2)
    }
}
