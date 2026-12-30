package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.SeededIdGenerator
import com.aember.analyzer.domain.engine.action.ActionExecutor
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.EndTurnAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Soul Snatcher pays each dead creature's owner: it is kept off the table by the deck with fewer creatures. */
class SoulSnatcherAITest {

    private val library = CoreCardLibrary.create()

    private fun Scenario.aiTurn(overrides: String = "") {
        val ai = TacticalAI(library, AISettings().let { if (overrides.isEmpty()) it else it.withOverrides(overrides) })
        val executor = ActionExecutor(library, SeededIdGenerator(2L))
        game.playBridge = executor
        val generator = ActionGenerator(library)
        for (step in 1..40) {
            val action = ai.choose(game, generator.generate(game))
            executor.execute(game, action)
            if (action is EndTurnAction) return
        }
    }

    private fun snatcher(ours: Array<String>, theirs: Array<String>) = scenario {
        player1 { house(House.DIS); hand("soul-snatcher"); deck(*ours) }
        player2 { deck(*theirs) }
    }

    @Test
    fun `it is discarded when the opponent's deck has more creatures`() {
        val s = snatcher(arrayOf("urchin"), arrayOf("troll", "valdr", "krump"))
        s.aiTurn()
        assertThat(s.p1.artifacts).isEmpty()
        assertThat(s.p1.discard).contains("soul-snatcher")
    }

    @Test
    fun `it is played when ours has as many`() {
        val s = snatcher(arrayOf("urchin", "dust-imp", "shooler"), arrayOf("troll"))
        s.aiTurn()
        assertThat(s.p1.artifacts.map { it.cardId }).containsExactly("soul-snatcher")
    }

    @Test
    fun `with the switch off it is played anyway`() {
        val s = snatcher(arrayOf("urchin"), arrayOf("troll", "valdr", "krump"))
        s.aiTurn("soulSnatcherGate=false")
        assertThat(s.p1.artifacts.map { it.cardId }).containsExactly("soul-snatcher")
    }
}
