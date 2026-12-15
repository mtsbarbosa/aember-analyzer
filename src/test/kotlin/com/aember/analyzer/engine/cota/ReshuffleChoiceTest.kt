package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ReshuffleChoiceTest {

    private val library = CoreCardLibrary.create()

    private fun returned(overrides: String = ""): List<String> {
        val ai = TacticalAI(library, AISettings().let { if (overrides.isEmpty()) it else it.withOverrides(overrides) })
        val scenario = scenario {
            player1 {
                house(House.DIS)
                hand("not-finished-with-you")
                discard("shooler", "troll", "bumpsy", "headhunter")
            }
            player2 {}
        }
        scenario.game.reshuffleHouseChooser = { p, c -> ai.chooseReshuffleHouse(scenario.game, p, c) }
        scenario.chooseHouse(House.DIS)
        scenario.play("not-finished-with-you")
        return scenario.p1.library.toList()
    }

    @Test
    fun `only the house with most to replay goes back`() {
        assertThat(returned()).containsExactlyInAnyOrder("troll", "bumpsy", "headhunter")
    }

    @Test
    fun `switched off, every creature goes back`() {
        assertThat(returned("recursionOneHouse=false"))
            .containsExactlyInAnyOrder("shooler", "troll", "bumpsy", "headhunter")
    }
}
