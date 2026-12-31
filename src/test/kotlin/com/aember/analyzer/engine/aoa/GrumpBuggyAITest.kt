package com.aember.analyzer.engine.aoa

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

/**
 * Grump Buggy stays in hand against a Banner of Battle deck with many more big creatures, unless it is the only card
 * of its deck that holds the opponent's amber back.
 */
class GrumpBuggyAITest {

    private val library = CoreCardLibrary.create()

    private val bannerDeck = arrayOf("banner-of-battle", "troll", "valdr", "krump")

    private fun Scenario.aiTurn(overrides: String) {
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

    private fun buggyPlayed(ours: Array<String>, theirs: Array<String>, overrides: String = ""): Boolean {
        val s = scenario {
            player1 { house(House.BROBNAR); hand("grump-buggy"); deck(*ours) }
            player2 { deck(*theirs) }
        }
        s.aiTurn(overrides)
        return s.p1.artifacts.any { it.cardId == "grump-buggy" }
    }

    @Test
    fun `it is left in hand against a banner deck with many more big creatures`() {
        assertThat(buggyPlayed(arrayOf("urchin"), bannerDeck)).isFalse()
    }

    @Test
    fun `it is played when no other card of ours takes their amber`() {
        assertThat(buggyPlayed(arrayOf("dust-imp"), bannerDeck)).isTrue()
    }

    @Test
    fun `it is played when their deck has no banner`() {
        assertThat(buggyPlayed(arrayOf("urchin"), arrayOf("troll", "valdr", "krump"))).isTrue()
    }

    @Test
    fun `it is played when their big creatures are not many more than ours`() {
        assertThat(buggyPlayed(arrayOf("urchin", "troll"), bannerDeck)).isTrue()
    }

    @Test
    fun `with the switch off it is played anyway`() {
        assertThat(buggyPlayed(arrayOf("urchin"), bannerDeck, "grumpBuggyGate=false")).isTrue()
    }
}
