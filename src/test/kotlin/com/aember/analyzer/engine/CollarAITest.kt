package com.aember.analyzer.engine

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.model.House
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Collar of Subordination (batch 135): it goes on an enemy creature, never on our own. */
class CollarAITest {
    private val library = com.aember.analyzer.engine.support.CoreCardLibrary.create()

    private fun game(): GameState {
        val g = EngineTestHelper.makeGame(activePlayerIndex = 0)
        g.activePlayer().activeHouse = House.DIS
        g.activePlayer().hand.add("collar-of-subordination")
        g.activePlayer().creatures.add(EngineTestHelper.creature("urchin", 0, owner = 0, power = 1))
        g.opponent().creatures.add(EngineTestHelper.creature("troll", 1, owner = 1, power = 8))
        g.opponent().creatures.add(EngineTestHelper.creature("dust-imp", 1, owner = 1, power = 2))
        return g
    }

    private fun plays(g: GameState) =
        ActionGenerator(library).generate(g).filterIsInstance<PlayCardAction>().filter { it.cardId == "collar-of-subordination" }

    @Test
    fun `only enemy creatures are offered`() {
        val g = game()
        val ids = plays(g).map { it.targetCreatureId }
        assertThat(ids).containsExactlyInAnyOrderElementsOf(g.opponent().creatures.map { it.instanceId })
    }

    @Test
    fun `the AI takes the most valuable creature`() {
        val g = game()
        val choice = TacticalAI(library, AISettings.DEFAULT).choose(g, plays(g)) as PlayCardAction
        assertThat(g.opponent().creatures.first { it.instanceId == choice.targetCreatureId }.cardId).isEqualTo("troll")
    }
}
