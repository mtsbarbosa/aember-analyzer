package com.aember.analyzer.engine

import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.EndTurnAction
import com.aember.analyzer.domain.engine.action.UseArtifactAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** With every house denied or banned, a turn is played without an active house (keyteki `HousePhase`). */
class NoActiveHouseTest {

    @Test
    fun `only Omni abilities and ending the turn are left without an active house`() {
        scenario {
            player1 {
                house(House.DIS)
                hand("dust-imp")
                inPlay("urchin")
                artifact("key-to-dis")
            }
        }.run {
            p1.noActiveHouse = true

            val actions = ActionGenerator(CoreCardLibrary.create()).generate(game)

            assertThat(actions).hasSize(2)
            assertThat(actions.filterIsInstance<UseArtifactAction>()).hasSize(1)
            assertThat(actions).contains(EndTurnAction)
        }
    }
}
