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

class GangerComboAITest {

    private val library = CoreCardLibrary.create()

    /** The AI plays out the rest of the turn. */
    private fun Scenario.aiTurn(overrides: String = "") {
        val ai = TacticalAI(library, AISettings().let { if (overrides.isEmpty()) it else it.withOverrides(overrides) })
        val executor = ActionExecutor(library, SeededIdGenerator(2L))
        game.playBridge = executor
        game.optionalFightDecliner = { _, value -> ai.declinesOptionalFight(value) }
        game.returnCreatureChooser = { p, options -> ai.chooseCreatureToReturn(game, p, options) }
        game.flankChooser = { p, cardId -> ai.chooseFlank(p, cardId) }
        game.playFromDiscardChooser = { p, ids -> ai.choosePlayFromDiscard(game, p, ids) }
        val generator = ActionGenerator(library)
        for (step in 1..40) {
            val action = ai.choose(game, generator.generate(game))
            executor.execute(game, action)
            if (action is EndTurnAction) return
        }
    }

    private fun drummernautBesideOthers() = scenario {
        player1 {
            house(House.BROBNAR)
            inPlay("cowfyne")
            inPlay("drummernaut")
            hand("ganger-chieftain")
        }
        player2 {}
    }

    @Test
    fun `Ganger Chieftain goes beside Drummernaut and the loop runs to the six-card limit`() {
        val scenario = drummernautBesideOthers()
        scenario.aiTurn()
        // Cowfyne reaps once, Drummernaut six times.
        assertThat(scenario.p1.amber).isEqualTo(7)
    }

    @Test
    fun `with the switch off Ganger takes the first flank`() {
        val scenario = drummernautBesideOthers()
        scenario.aiTurn("neighborPlacement=false")
        assertThat(scenario.p1.amber).isLessThan(7)
    }

    private fun drummernautOnTheLeft() = scenario {
        player1 {
            house(House.BROBNAR)
            inPlay("drummernaut")
            inPlay("dust-imp")
            hand("firespitter")
            deck("ganger-chieftain")
        }
        player2 {}
    }

    @Test
    fun `a creature is not placed where it buries Drummernaut`() {
        val scenario = drummernautOnTheLeft()
        scenario.aiTurn()
        assertThat(scenario.p1.creatures.first().cardId).isEqualTo("drummernaut")

        val off = drummernautOnTheLeft()
        off.aiTurn("neighborPlacement=false")
        assertThat(off.p1.creatures.first().cardId).isEqualTo("firespitter")
    }

    private fun exhumeBoard() = scenario {
        player1 {
            house(House.DIS)
            inPlay("drummernaut")
            hand("exhume")
            discard("drummernaut", "ganger-chieftain")
        }
        player2 { inPlay("dust-imp") }
    }

    @Test
    fun `Exhume takes Ganger Chieftain to fight beside Drummernaut and get it back to hand`() {
        val scenario = exhumeBoard()
        scenario.aiTurn()
        assertThat(scenario.p1.hand).contains("ganger-chieftain")
        assertThat(scenario.p2.creatures).isEmpty()

        val off = exhumeBoard()
        off.aiTurn("exhumeSmart=false")
        assertThat(off.p1.discard).contains("ganger-chieftain")
    }

    @Test
    fun `Exhume takes Drummernaut to get Ganger Chieftain back to hand`() {
        val scenario = scenario {
            player1 {
                house(House.DIS)
                inPlay("ganger-chieftain")
                hand("exhume")
                discard("groggins", "drummernaut")
            }
            player2 {}
        }
        scenario.aiTurn()
        assertThat(scenario.p1.hand).contains("ganger-chieftain")
    }

    @Test
    fun `Exhume leaves Drummernaut when there is no Giant to take back`() {
        val scenario = scenario {
            player1 {
                house(House.DIS)
                hand("exhume")
                discard("drummernaut", "groggins")
            }
            player2 {}
        }
        scenario.aiTurn()
        assertThat(scenario.p1.creatures.map { it.cardId }).containsExactly("groggins")
    }

    private fun exhumeBesideDrummernaut() = scenario {
        player1 {
            house(House.DIS)
            inPlay("drummernaut")
            inPlay("dust-imp")
            hand("exhume")
            discard("firespitter")
            deck("ganger-chieftain")
        }
        player2 {}
    }

    @Test
    fun `a creature an effect plays takes its flank like one played from hand`() {
        val scenario = exhumeBesideDrummernaut()
        scenario.aiTurn()
        assertThat(scenario.p1.creatures.map { it.cardId }).containsExactly("drummernaut", "dust-imp", "firespitter")

        val off = exhumeBesideDrummernaut()
        off.aiTurn("effectPlacement=false")
        assertThat(off.p1.creatures.first().cardId).isEqualTo("firespitter")
    }
}
