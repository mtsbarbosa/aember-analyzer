package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.engine.model.KeyColor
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
 * keyteki specs of 03-WC, parity batch 35: The Red Baron, Kompsos Haruspex, Livia the Elder.
 */
class WcParityBatch35Test {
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

    // The Red Baron

    private fun forged(color: KeyColor, baronIsOurs: Boolean): Scenario = scenario {
        player1 {
            house(House.BROBNAR); amber(if (baronIsOurs) 2 else 3); deck(*filler)
            if (baronIsOurs) { inPlay("the-red-baron"); inPlay("brammo") } else inPlay("troll")
        }
        player2 {
            amber(8); deck(*filler)
            if (baronIsOurs) { inPlay("krump"); inPlay("troll") } else inPlay("the-red-baron")
        }
    }.also { s ->
        s.chooseHouse(House.BROBNAR)
        s.game.keyColorChooser = { _, _ -> color }
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `the red baron is elusive only while the opponent's red key is forged`() {
        val red = forged(KeyColor.RED, baronIsOurs = true)
        red.fight("krump", "the-red-baron")
        assertThat(red.p2Creature("krump").damage).isEqualTo(0)
        assertThat(red.p1Creature("the-red-baron").damage).isEqualTo(0)
        red.fight("troll", "the-red-baron")
        assertThat(red.p1.discard).contains("the-red-baron")

        for (color in listOf(KeyColor.BLUE, KeyColor.YELLOW)) {
            val s = forged(color, baronIsOurs = true)
            s.fight("krump", "the-red-baron")
            assertThat(s.p1.discard).describedAs("$color").contains("the-red-baron")
        }
    }

    @Test
    fun `the red baron does not give elusive to others`() {
        val s = forged(KeyColor.RED, baronIsOurs = true)
        s.fight("troll", "brammo")
        assertThat(s.p1.discard).contains("brammo")
    }

    @Test
    fun `the red baron steals on reap with its own red key`() {
        val red = forged(KeyColor.RED, baronIsOurs = false)
        red.reap("the-red-baron")
        assertThat(red.p2.amber to red.p1.amber).isEqualTo(4 to 2)
        for (color in listOf(KeyColor.BLUE, KeyColor.YELLOW)) {
            val s = forged(color, baronIsOurs = false)
            s.reap("the-red-baron")
            assertThat(s.p2.amber to s.p1.amber).describedAs("$color").isEqualTo(3 to 3)
        }
    }

    // Kompsos Haruspex

    private fun haruspex() = scenario {
        player1 { house(House.BROBNAR); amber(4); inPlay("kompsos-haruspex"); inPlay("brammo"); deck(*filler) }
        player2 { amber(2); inPlay("troll"); inPlay("urchin"); inPlay("krump"); deck(*filler) }
    }.also { it.chooseHouse(House.BROBNAR) }

    @Test
    fun `kompsos haruspex makes friendly play effects reap effects too`() {
        val s = haruspex()
        s.reap("brammo")
        assertThat(s.p2Creature("troll").damage).isEqualTo(2)
        assertThat(s.p2Creature("krump").damage).isEqualTo(2)
    }

    @Test
    fun `the opponent's play effects do not trigger on their reap`() {
        val s = haruspex()
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.reap("urchin")
        assertThat(s.p1.amber to s.p2.amber).isEqualTo(4 to 3)
    }

    // Livia the Elder

    private fun livia() = scenario {
        player1 {
            house(House.SAURIAN); deck(*filler)
            inPlay("livia-the-elder"); inPlay("brammo"); inPlay("thero-centurion"); inPlay("legatus-raptor")
        }
        player2 { amber(2); inPlay("troll"); inPlay("krump"); inPlay("bad-penny"); deck(*filler) }
    }.also { it.chooseHouse(House.SAURIAN) }

    @Test
    fun `livia may decline, and nothing is shared`() {
        val s = livia()
        s.confirms(false)
        s.reap("livia-the-elder")
        assertThat(s.p1Creature("livia-the-elder").capturedAmber).isEqualTo(0)
        s.reap("thero-centurion")
        assertThat(s.p2.amber).isEqualTo(2)
        assertThat(s.p1Creature("thero-centurion").capturedAmber).isEqualTo(0)
    }

    @Test
    fun `exalting livia makes fight effects trigger on reap`() {
        val s = livia()
        s.reap("livia-the-elder")
        assertThat(s.p1Creature("livia-the-elder").capturedAmber).isEqualTo(1)
        s.reap("thero-centurion")
        assertThat(s.p2.amber).isEqualTo(1)
        assertThat(s.p1Creature("thero-centurion").capturedAmber).isEqualTo(1)
    }

    @Test
    fun `exalting livia makes reap effects trigger on fight, until the turn ends`() {
        val s = livia()
        s.reap("livia-the-elder")
        s.picks("legatus-raptor")
        s.fight("legatus-raptor", "bad-penny")
        assertThat(s.p1Creature("legatus-raptor").capturedAmber).isEqualTo(1)
        assertThat(s.p1.fightReapShared).isTrue()
        s.endTurn()
        assertThat(s.p1.fightReapShared).isFalse()
    }
}
