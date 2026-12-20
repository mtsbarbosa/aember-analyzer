package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of Hit and Run (03-WC) and of three Core cards the WC decks lean on: Too Much to Protect,
 * Interdimensional Graft and Wild Wormhole (01-Core). Prompts are scripted through `GameState.creaturePicker`.
 */
class WcParityBatch3Test {
    private fun PlayerState.creature(id: String) = creatures.single { it.cardId == id }
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    private class Script(val picks: MutableList<String>) { val offered = mutableListOf<List<String>>() }

    private fun Scenario.script(vararg picks: String): Script {
        val s = Script(picks.toMutableList())
        game.creaturePicker = { _, _, options: List<InPlayCard> ->
            s.offered += options.map { it.cardId }
            val want = s.picks.removeFirstOrNull()
            options.firstOrNull { it.cardId == want }
        }
        return s
    }

    // ---- hit-and-run
    private fun hitAndRun() = scenario {
        player1 { house(House.SHADOWS); inPlay("flaxia"); inPlay("knoxx"); inPlay("helper-bot"); hand("hit-and-run") }
        player2 { amber(4); inPlay("lamindra"); inPlay("troll") }
    }

    @Test
    fun `hit and run on a friendly creature that dies leaves the others to return`() {
        val s = hitAndRun()
        val script = s.script("helper-bot", "knoxx")
        s.play("hit-and-run")
        assertThat(script.offered[0]).containsExactlyInAnyOrder("flaxia", "knoxx", "helper-bot", "lamindra", "troll")
        assertThat(script.offered[1]).containsExactlyInAnyOrder("flaxia", "knoxx")
        assertThat(s.p1.hand).contains("knoxx")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("flaxia")
        assertThat(s.p2.creatures.map { it.cardId }).containsExactlyInAnyOrder("lamindra", "troll")
    }

    @Test
    fun `hit and run hits a friendly creature that survives and returns another`() {
        val s = hitAndRun()
        val script = s.script("flaxia", "knoxx")
        s.play("hit-and-run")
        assertThat(script.offered[1]).containsExactlyInAnyOrder("flaxia", "knoxx", "helper-bot")
        assertThat(s.p1.hand).contains("knoxx")
        assertThat(s.p1.creature("flaxia").damage).isEqualTo(2)
        assertThat(s.p2.creatures).hasSize(2)
    }

    @Test
    fun `hit and run hits an enemy creature and returns a friendly one`() {
        val s = hitAndRun()
        s.script("troll", "knoxx")
        s.play("hit-and-run")
        assertThat(s.p1.hand).contains("knoxx")
        assertThat(s.p2.creature("troll").damage).isEqualTo(2)
        assertThat(s.p2.creatures).hasSize(2)
        assertThat(s.p1.creatures.map { it.cardId }).containsExactlyInAnyOrder("flaxia", "helper-bot")
    }

    @Test
    fun `hit and run on a warded enemy only uses up the ward`() {
        val s = hitAndRun()
        s.p2.creature("troll").ward = true
        s.script("troll", "knoxx")
        s.play("hit-and-run")
        assertThat(s.p1.hand).contains("knoxx")
        assertThat(s.p2.creature("troll").damage).isEqualTo(0)
        assertThat(s.p2.creature("troll").ward).isFalse()
    }

    // ---- too-much-to-protect
    private fun tmtp(vararg theirs: String) = scenario {
        player1 { house(House.SHADOWS); hand("too-much-to-protect"); deck(*filler) }
        player2 { amber(14); theirs.forEach { inPlay(it) }; deck(*filler) }
    }

    @Test
    fun `too much to protect steals all but 6`() {
        val s = tmtp()
        s.play("too-much-to-protect")
        assertThat(s.p1.amber).isEqualTo(9)
        assertThat(s.p2.amber).isEqualTo(6)
    }

    @Test
    fun `too much to protect does nothing against the vaultkeeper`() {
        val s = tmtp("the-vaultkeeper")
        s.play("too-much-to-protect")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(14)
    }

    @Test
    fun `too much to protect does nothing against odoac holding amber`() {
        val s = tmtp("odoac-the-patrician")
        s.p2.creature("odoac-the-patrician").capturedAmber = 1
        s.play("too-much-to-protect")
        assertThat(s.p1.amber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(14)
    }

    @Test
    fun `too much to protect works against odoac with no amber`() {
        val s = tmtp("odoac-the-patrician")
        s.play("too-much-to-protect")
        assertThat(s.p1.amber).isEqualTo(9)
        assertThat(s.p2.amber).isEqualTo(6)
    }

    // ---- interdimensional-graft
    private fun graft(oppAmber: Int = 5) = scenario {
        player1 { house(House.LOGOS); hand("interdimensional-graft"); inPlay("dextre"); deck(*filler) }
        player2 { amber(oppAmber); hand("key-charge", "hunting-witch", "dust-pixie", "ancient-bear"); inPlay("snufflegator"); deck(*filler) }
    }

    @Test
    fun `graft takes the remaining amber when the opponent forges in the key phase`() {
        val s = graft()
        s.play("interdimensional-graft")
        s.p2.amber = 9
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(4)
    }

    @Test
    fun `graft takes the remaining amber when a card forges during their turn`() {
        val s = graft()
        s.play("interdimensional-graft")
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(5)
        s.chooseHouse(House.UNTAMED)
        s.p2.amber = 9
        s.play("key-charge")
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(3)
    }

    @Test
    fun `graft triggers for every key forged during their turn`() {
        val s = graft()
        s.play("interdimensional-graft")
        s.p2.amber = 15
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(10)
        s.chooseHouse(House.UNTAMED)
        s.p2.amber = 12
        s.play("key-charge")
        assertThat(s.p2.keys).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(0)
        assertThat(s.p1.amber).isEqualTo(15)
    }

    @Test
    fun `graft does not trigger on later turns`() {
        val s = graft()
        s.play("interdimensional-graft")
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.play("dust-pixie")
        assertThat(s.p2.amber).isEqualTo(7)
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.endTurn()
        assertThat(s.p2.keys).isEqualTo(1)
        assertThat(s.p1.amber).isEqualTo(1)
    }

    // ---- wild-wormhole
    private fun wormhole(top: String, extraHand: Array<String> = emptyArray(), theirs: Array<String> = arrayOf("inka-the-spider", "ember-imp")) = scenario {
        player1 { house(House.LOGOS); hand("wild-wormhole", *extraHand); inPlay("ganymede-archivist"); deck(top, *filler) }
        player2 { theirs.forEach { inPlay(it) }; deck(*filler) }
    }

    @Test
    fun `wild wormhole plays a creature from the top of the deck`() {
        val s = wormhole("dextre")
        s.play("wild-wormhole")
        assertThat(s.p1.creatures.map { it.cardId }).contains("dextre")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `wild wormhole plays an artifact from the top of the deck`() {
        val s = wormhole("gauntlet-of-command")
        s.play("wild-wormhole")
        assertThat(s.p1.artifacts.map { it.cardId }).contains("gauntlet-of-command")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `wild wormhole plays an upgrade onto a creature`() {
        val s = wormhole("way-of-the-bear")
        s.play("wild-wormhole")
        assertThat(s.p1.creature("ganymede-archivist").upgrades).isNotEmpty
        assertThat(s.p1.amber).isEqualTo(2)
    }

    @Test
    fun `wild wormhole leaves an upgrade on the deck with no creature to take it`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("wild-wormhole"); deck("way-of-the-bear", *filler) }
            player2 { deck(*filler) }
        }
        s.play("wild-wormhole")
        assertThat(s.p1.library.first()).isEqualTo("way-of-the-bear")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `wild wormhole returns an alpha card to the top of the deck`() {
        val s = wormhole("eureka")
        s.play("wild-wormhole")
        assertThat(s.p1.library.first()).isEqualTo("eureka")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `wild wormhole keeps kelifi dragon on the deck without the amber`() {
        val s = wormhole("kelifi-dragon")
        s.play("wild-wormhole")
        assertThat(s.p1.library.first()).isEqualTo("kelifi-dragon")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `wild wormhole plays no third card under ember imp`() {
        val s = wormhole("dextre", arrayOf("archimedes"))
        s.play("archimedes")
        s.play("wild-wormhole")
        assertThat(s.p1.library.first()).isEqualTo("dextre")
        assertThat(s.p1.amber).isEqualTo(1)
    }

    @Test
    fun `wild wormhole keeps kelifi dragon and an alpha card on the deck under ember imp`() {
        listOf("kelifi-dragon", "eureka").forEach { top ->
            val s = wormhole(top, arrayOf("archimedes"))
            s.play("archimedes")
            s.play("wild-wormhole")
            assertThat(s.p1.library.first()).isEqualTo(top)
            assertThat(s.p1.amber).isEqualTo(1)
        }
    }
}
