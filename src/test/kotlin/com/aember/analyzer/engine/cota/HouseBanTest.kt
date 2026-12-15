package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class HouseBanTest {

    private val library = CoreCardLibrary.create()

    private fun Scenario.banned(overrides: String = ""): House? {
        val ai = TacticalAI(library, AISettings().let { if (overrides.isEmpty()) it else it.withOverrides(overrides) })
        game.houseBanChooser = { p -> ai.chooseHouseBan(game, p) }
        reap("tezmal")
        return p2.deniedHousesNextTurn.singleOrNull()
    }

    @Test
    fun `a second Tezmal ban adds to the first`() {
        val scenario = scenario {
            player1 {
                house(House.DIS)
                inPlay("tezmal")
                inPlay("tezmal")
            }
            player2 {
                inPlay("troll")
                inPlay("dust-imp")
            }
        }
        scenario.run {
            val ai = TacticalAI(library)
            game.houseBanChooser = { p -> ai.chooseHouseBan(game, p) }
            reap("tezmal")
            reap("tezmal")
            assertThat(p2.deniedHousesNextTurn).containsExactlyInAnyOrder(House.BROBNAR, House.DIS)
        }
    }

    @Test
    fun `an empty board is judged by what the opponent can still hold`() {
        fun board() = scenario {
            player1 {
                house(House.DIS)
                inPlay("tezmal")
            }
            player2 {
                house(House.BROBNAR, House.LOGOS)
                hand("mother")
                discard("troll")
            }
        }
        assertThat(board().banned()).isEqualTo(House.LOGOS)
        assertThat(board().banned("houseBanSmart=false")).isEqualTo(House.BROBNAR)
    }

    @Test
    fun `about to forge, the house with the steal cards is banned`() {
        fun board(amber: Int) = scenario {
            player1 {
                house(House.DIS)
                inPlay("tezmal")
                amber(amber)
            }
            player2 {
                hand("troll", "troll", "troll", "urchin", "urchin", "urchin")
                deck("troll", "troll", "troll", "troll", "urchin", "urchin")
            }
        }
        assertThat(board(5).banned()).isEqualTo(House.SHADOWS)
        assertThat(board(0).banned()).isEqualTo(House.BROBNAR)
    }
}
