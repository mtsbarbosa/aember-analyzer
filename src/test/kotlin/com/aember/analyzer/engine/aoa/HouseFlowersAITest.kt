package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ChooseHouseAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class HouseFlowersAITest {

    private val library = CoreCardLibrary.create()

    private fun chosenHouse(scenario: Scenario, overrides: String): House {
        val ai = TacticalAI(library, AISettings().withOverrides(overrides))
        val choice = ai.choose(scenario.game, ActionGenerator(library).generate(scenario.game))
        return (choice as ChooseHouseAction).house
    }

    @Test
    fun `a full discard pile makes Soldiers to Flowers worth its house`() {
        val scenario = scenario {
            player1 {
                house(House.UNTAMED, House.MARS)
                hand("soldiers-to-flowers", "zorg", "yxilo-bolter")
                discard("dharna", "flaxia", "duskwitch", "knoxx", "mindworm", "grovekeeper")
            }
            player2 {}
        }
        assertThat(chosenHouse(scenario, "houseFlowersWeight=0")).isEqualTo(House.MARS)
        assertThat(chosenHouse(scenario, "houseFlowersWeight=0.6")).isEqualTo(House.UNTAMED)
    }
}
