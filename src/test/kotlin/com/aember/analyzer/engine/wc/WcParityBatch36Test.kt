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
 * keyteki specs of 03-WC, parity batch 36: Creed of Nurture.
 */
class WcParityBatch36Test {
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

    private fun creed() = scenario {
        player1 {
            house(House.BROBNAR); hand("eldest-bear", "snufflegator"); deck(*filler)
            inPlay("firespitter"); artifact("creed-of-nurture")
        }
        player2 { inPlay("briar-grubbling"); inPlay("troll"); deck(*filler) }
    }.also { it.chooseHouse(House.BROBNAR) }

    private fun Scenario.nurture() {
        chooses("eldest-bear")
        picks("firespitter")
        useAbility("creed-of-nurture", "Omni")
    }

    @Test
    fun `creed of nurture is destroyed and gives the revealed text box`() {
        val s = creed()
        s.nurture()
        assertThat(s.p1.discard).contains("creed-of-nurture")
        assertThat(s.p1.hand).contains("eldest-bear")
        val spitter = s.p1.creature("firespitter")
        assertThat(spitter.traits).contains("giant", "witch")
        assertThat(spitter.keywords["assault"]).isEqualTo(3)
    }

    @Test
    fun `printed and gained before fight abilities both resolve`() {
        val s = creed()
        s.nurture()
        s.fight("firespitter", "briar-grubbling")
        assertThat(s.p1.amber).isEqualTo(2)
        assertThat(s.p2.creature("troll").damage).isEqualTo(1)
        assertThat(s.p1.creature("firespitter").damage).isEqualTo(4)
        assertThat(s.p2.discard).contains("briar-grubbling")
    }

    @Test
    fun `the gained text lasts only until the turn ends`() {
        val s = creed()
        s.nurture()
        s.endTurn()
        val spitter = s.p1.creature("firespitter")
        assertThat(spitter.gainedText).isEmpty()
        assertThat(spitter.traits).containsExactly("giant")
        assertThat(spitter.grantedKeywordsThisTurn).isEmpty()
    }

    @Test
    fun `a gained aura works`() {
        val s = scenario {
            player1 { house(House.BROBNAR); hand("troll", "bulwark"); deck(*filler); inPlay("urchin"); inPlay("brammo"); artifact("creed-of-nurture") }
            player2 { deck(*filler) }
        }
        s.chooseHouse(House.BROBNAR)
        s.chooses("bulwark")
        s.picks("urchin")
        s.useAbility("creed-of-nurture", "Omni")
        assertThat(s.p1.creature("brammo").armor).isEqualTo(3) // 1 printed, +2 from the gained Bulwark text
    }
}
