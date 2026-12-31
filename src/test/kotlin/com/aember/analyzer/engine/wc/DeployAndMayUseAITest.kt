package com.aember.analyzer.engine.wc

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

class DeployAndMayUseAITest {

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

    private fun Scenario.line() = p1.creatures.map { it.cardId }

    private fun weasandWithTwoCreatures() = scenario {
        player1 {
            house(House.SHADOWS)
            inPlay("bad-penny")
            inPlay("silvertooth")
            hand("weasand")
        }
        player2 {}
    }

    @Test
    fun `Weasand is deployed between two creatures`() {
        val scenario = weasandWithTwoCreatures()
        scenario.aiTurn()
        assertThat(scenario.line()).containsExactly("bad-penny", "weasand", "silvertooth")
    }

    @Test
    fun `with the switch off Weasand takes a flank and dies`() {
        val scenario = weasandWithTwoCreatures()
        scenario.aiTurn("deployPlacement=false")
        assertThat(scenario.p1.discard).contains("weasand")
    }

    @Test
    fun `the other creatures are played before Weasand so it has two sides`() {
        val scenario = scenario {
            player1 {
                house(House.SHADOWS)
                hand("weasand", "bad-penny", "a-vinda")
            }
            player2 {}
        }
        scenario.aiTurn()
        assertThat(scenario.line()).hasSize(3)
        assertThat(scenario.line()[1]).isEqualTo("weasand")
    }

    @Test
    fun `Code Monkey goes between two creatures of one house and archives both`() {
        val scenario = scenario {
            player1 {
                house(House.LOGOS)
                inPlay("rotgrub")
                inPlay("impspector")
                hand("code-monkey")
            }
            player2 {}
        }
        scenario.aiTurn()
        assertThat(scenario.p1.archives).containsExactlyInAnyOrder("rotgrub", "impspector")
        assertThat(scenario.p1.amber).isEqualTo(2)
    }

    private fun pheromones(active: House, creatureExhausted: Boolean = false) = scenario {
        player1 {
            house(active)
            artifact("combat-pheromones")
            inPlay("storm-crawler", exhausted = creatureExhausted)
        }
        player2 {}
    }

    @Test
    fun `Combat Pheromones is kept on a Mars turn`() {
        val scenario = pheromones(House.MARS)
        scenario.aiTurn()
        assertThat(scenario.p1.artifacts.map { it.cardId }).containsExactly("combat-pheromones")
    }

    @Test
    fun `Combat Pheromones is kept with no ready Mars card`() {
        val scenario = pheromones(House.LOGOS, creatureExhausted = true)
        scenario.aiTurn()
        assertThat(scenario.p1.artifacts.map { it.cardId }).containsExactly("combat-pheromones")
    }

    @Test
    fun `Combat Pheromones lets a ready Mars creature reap off house`() {
        val scenario = pheromones(House.LOGOS)
        scenario.aiTurn()
        assertThat(scenario.p1.artifacts).isEmpty()
        assertThat(scenario.p1.amber).isEqualTo(1)
    }

    @Test
    fun `Combat Pheromones picks a ready Mars creature over bigger exhausted ones`() {
        val scenario = scenario {
            player1 {
                house(House.LOGOS)
                artifact("combat-pheromones")
                inPlay("storm-crawler", exhausted = true)
                inPlay("collector-worm", exhausted = true)
                inPlay("uxlyx-the-zookeeper")
            }
            player2 {}
        }
        scenario.aiTurn()
        assertThat(scenario.p1.amber).isEqualTo(1)
    }
}
