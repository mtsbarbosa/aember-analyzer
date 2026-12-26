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

class SacrificeAndCaptureAITest {

    private val library = CoreCardLibrary.create()

    /** The AI plays out the rest of the turn. */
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

    private fun lifeForALife(own: String, vararg enemies: String) = scenario {
        player1 {
            house(House.SHADOWS)
            inPlay(own)
            hand("life-for-a-life")
        }
        player2 { enemies.forEach { inPlay(it) } }
    }

    @Test
    fun `Life for a Life trades a weak creature for a strong enemy one`() {
        val scenario = lifeForALife("urchin", "krump")
        scenario.aiTurn()
        assertThat(scenario.p1.discard).contains("urchin", "life-for-a-life")
        assertThat(scenario.p2.discard).contains("krump")
    }

    @Test
    fun `with the switch off Life for a Life is never used while we have a creature`() {
        val scenario = lifeForALife("urchin", "krump")
        scenario.aiTurn("sacrificeJudged=false")
        assertThat(scenario.p2.creatures.map { it.cardId }).containsExactly("krump")
        assertThat(scenario.p1.creatures.map { it.cardId }).containsExactly("urchin")
    }

    @Test
    fun `Life for a Life does not give up a strong creature for a weak one`() {
        val scenario = lifeForALife("troll", "dust-pixie")
        scenario.aiTurn()
        assertThat(scenario.p1.creatures.map { it.cardId }).containsExactly("troll")
    }

    @Test
    fun `Life for a Life is not played onto our own creatures alone`() {
        val scenario = lifeForALife("urchin")
        scenario.aiTurn()
        assertThat(scenario.p1.creatures.map { it.cardId }).containsExactly("urchin")
    }

    private fun pandemonium() = scenario {
        player1 {
            house(House.DIS)
            hand("pandemonium")
            amber(3)
        }
        player2 { listOf("krump", "bumpsy", "valdr").forEach { inPlay(it) } }
    }

    @Test
    fun `Pandemonium is discarded when it would only cost us amber`() {
        val scenario = pandemonium()
        scenario.aiTurn()
        assertThat(scenario.p1.amber).isEqualTo(3)
        assertThat(scenario.p2.creatures.sumOf { it.capturedAmber }).isZero()
    }

    @Test
    fun `with the limit off Pandemonium is played for its pip anyway`() {
        val scenario = pandemonium()
        scenario.aiTurn("mutualCaptureLimit=0")
        assertThat(scenario.p2.creatures.sumOf { it.capturedAmber }).isEqualTo(3)
    }

    @Test
    fun `Pandemonium is played when it takes amber from the opponent`() {
        val scenario = scenario {
            player1 {
                house(House.DIS)
                inPlay("pit-demon")
                hand("pandemonium")
            }
            player2 { amber(3) }
        }
        scenario.aiTurn()
        assertThat(scenario.p1.discard).contains("pandemonium")
        assertThat(scenario.p1.creatures.single().capturedAmber).isEqualTo(1)
    }
}
