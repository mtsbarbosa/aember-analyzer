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
import com.aember.analyzer.domain.engine.model.keywordValue
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * keyteki specs of 03-WC, parity batch 37: the Mimic Gel cases batch 19 left out.
 */
class WcParityBatch37Test {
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

    // deploy

    @Test
    fun `mimic gel copies the deploy keyword and may stand inside the battleline`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("batdrone"); inPlay("tantadlin"); inPlay("titan-guardian"); hand("mimic-gel"); deck(*filler) }
            player2 { inPlay("lamindra"); deck(*filler) }
        }
        s.chooseHouse(House.LOGOS)
        s.picks("lamindra")
        s.chooses("position 1")
        s.play("mimic-gel", flank = 0)
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("batdrone", "mimic-gel", "tantadlin", "titan-guardian")
        val gel = s.p1.creature("mimic-gel")
        assertThat(gel.traits).contains("thief", "elf")
        assertThat(gel.house).isEqualTo(House.LOGOS)
        assertThat(gel.keywords).containsKeys("deploy", "elusive")
    }

    // the copy keeps the copied text after the original has left (Praefectus Ludo)

    private fun ludo(shuffled: String) = scenario {
        player1 { house(House.LOGOS); inPlay("praefectus-ludo"); inPlay("hapsis"); inPlay("daughter"); hand("mimic-gel"); deck(*filler) }
        player2 { hand("lost-in-the-woods", "perilous-wild", "champion-tabris"); deck(*filler) }
    }.also { s ->
        s.chooseHouse(House.LOGOS)
        s.picks("praefectus-ludo")
        s.play("mimic-gel", flank = 0)
        s.p1.creature("daughter").capturedAmber = 5
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.game.shuffleChooser = { _, friendly, enemy, _, _ ->
            friendly to enemy.filter { it.cardId == "praefectus-ludo" || it.cardId == shuffled }
        }
        s.play("lost-in-the-woods")
        s.play("perilous-wild")
    }

    @Test
    fun `the copied aura stays when the original Praefectus Ludo is shuffled away`() {
        val s = ludo("hapsis")
        assertThat(s.p1.creatures.map { it.cardId }).contains("mimic-gel")
        assertThat(s.p1.discard).contains("daughter")
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `the copied aura goes with the Mimic Gel`() {
        val s = ludo("mimic-gel")
        assertThat(s.p1.creatures.map { it.cardId }).contains("hapsis")
        assertThat(s.p1.discard).contains("daughter")
        assertThat(s.p2.amber).isEqualTo(7)
    }

    // gained abilities of a copy

    private fun copying(target: String) = scenario {
        player1 { house(House.LOGOS); inPlay("hapsis"); inPlay("daughter"); artifact("creed-of-nurture"); hand("mimic-gel"); deck(*filler) }
        player2 { amber(3); inPlay("umbra"); inPlay(target); deck(*filler) }
    }.also { s ->
        s.chooseHouse(House.LOGOS)
        s.picks(target)
        s.play("mimic-gel", flank = 0)
        s.p1.creature("mimic-gel").exhausted = false
    }

    @Test
    fun `a copy of Sequis captures on reap`() {
        val s = copying("sequis")
        s.reap("mimic-gel")
        assertThat(s.p1.creature("mimic-gel").capturedAmber).isEqualTo(1)
        assertThat(s.p2.amber).isEqualTo(2)
    }

    @Test
    fun `a copy of Bordan has its action`() {
        val s = copying("bordan-the-redeemed")
        s.useAbility("mimic-gel", "Capture 2A")
        assertThat(s.p1.creature("mimic-gel").capturedAmber).isEqualTo(2)
        assertThat(s.p2.amber).isEqualTo(1)
    }

    @Test
    fun `a Mimic Gel back in hand has no copied text to give`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("hapsis"); inPlay("daughter"); artifact("creed-of-nurture"); hand("mimic-gel"); deck(*filler) }
            player2 { amber(3); inPlay("sequis"); deck(*filler) }
        }
        s.chooseHouse(House.LOGOS)
        s.chooses("mimic-gel")
        s.picks("daughter")
        s.useAbility("creed-of-nurture", "Omni")
        s.reap("daughter")
        assertThat(s.p1.creature("daughter").capturedAmber).isEqualTo(0)
        assertThat(s.p2.amber).isEqualTo(3)
    }

    // alpha, lasting effects, Stilt-Kin, Scowly Caper

    @Test
    fun `an alpha creature copied after the first play sends the gel back to hand`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("batdrone"); hand("mimic-gel", "phase-shift"); deck(*filler) }
            player2 { inPlay("bumblebird"); inPlay("troll"); deck(*filler) }
        }
        s.chooseHouse(House.LOGOS)
        s.reap("batdrone")
        s.picks("bumblebird")
        s.play("mimic-gel", flank = 0)
        assertThat(s.p1.hand).contains("mimic-gel")
        assertThat(s.p1.creatures.map { it.cardId }).containsExactly("batdrone")
    }

    @Test
    fun `lasting effects on the copied creature are not copied`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("dextre"); artifact("spectral-tunneler"); hand("mimic-gel"); deck(*filler) }
            player2 { deck(*filler) }
        }
        s.chooseHouse(House.LOGOS)
        s.useAbility("spectral-tunneler", "Action")
        s.picks("dextre")
        s.play("mimic-gel", flank = 1)
        s.p1.creature("mimic-gel").exhausted = false
        val hand = s.p1.hand.size
        s.reap("mimic-gel")
        assertThat(s.p1.hand).hasSize(hand)
    }

    @Test
    fun `a copy of Stilt-Kin readies and fights when a giant is played beside it`() {
        val s = scenario {
            player1 { house(House.LOGOS); inPlay("stilt-kin"); hand("mimic-gel", "foozle"); deck(*filler) }
            player2 { inPlay("hunting-witch"); deck(*filler) }
        }
        s.chooseHouse(House.LOGOS)
        s.picks("stilt-kin")
        s.play("mimic-gel", flank = 0)
        s.endTurn()
        s.chooseHouse(House.UNTAMED)
        s.endTurn()
        s.chooseHouse(House.BROBNAR)
        s.picks("hunting-witch")
        s.play("foozle", flank = 0)
        assertThat(s.p2.discard).contains("hunting-witch")
    }

    @Test
    fun `a copy of Scowly Caper can be used as any house by its new controller`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("scowly-caper"); inPlay("groggins"); deck(*filler) }
            player2 { house(House.LOGOS); hand("mimic-gel"); deck(*filler) }
        }
        s.chooseHouse(House.SHADOWS)
        s.endTurn()
        s.chooseHouse(House.LOGOS)
        s.picks("scowly-caper")
        s.play("mimic-gel", flank = 0)
        assertThat(s.p1.creatures.map { it.cardId }).contains("mimic-gel")
        s.endTurn()
        s.chooseHouse(House.SHADOWS)
        s.p1.creature("mimic-gel").exhausted = false
        val before = s.p1.amber
        s.reap("mimic-gel")
        assertThat(s.p1.amber).isEqualTo(before + 1)
    }

    // put into play by an effect (Gebuk)

    private fun gebuk(withOther: Boolean) = scenario {
        player1 { house(House.DIS); inPlay("gebuk"); if (withOther) inPlay("dextre"); deck("mimic-gel", "dust-imp") }
        player2 { inPlay("troll"); deck(*filler) }
    }.also { it.chooseHouse(House.DIS) }

    @Test
    fun `a Mimic Gel put into play enters as a copy`() {
        val s = gebuk(withOther = true)
        s.picks("dextre")
        s.fight("gebuk", "troll")
        assertThat(s.p1.creature("mimic-gel").copyOf).isEqualTo("dextre")
    }
}
