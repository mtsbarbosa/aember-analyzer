package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class OptionalFightAndReturnTest {

    private val library = CoreCardLibrary.create()

    private fun Scenario.seat(overrides: String = "") {
        val ai = TacticalAI(library, AISettings().let { if (overrides.isEmpty()) it else it.withOverrides(overrides) })
        game.optionalFightDecliner = { _, value -> ai.declinesOptionalFight(value) }
        game.returnCreatureChooser = { p, options -> ai.chooseCreatureToReturn(game, p, options) }
    }

    private fun gangerIntoABiggerCreature() = scenario {
        player1 {
            house(House.BROBNAR)
            inPlay("bumpsy")
            hand("ganger-chieftain")
        }
        player2 { inPlay("troll") }
    }

    @Test
    fun `a may ready and fight that only loses our creature is declined`() {
        val scenario = gangerIntoABiggerCreature()
        scenario.seat()
        scenario.run {
            play("ganger-chieftain")
            assertThat(p1.creatures.map { it.cardId }).contains("bumpsy")
            assertThat(p2.creatures.single().damage).isZero()
        }
    }

    @Test
    fun `with the switch off the fight is taken`() {
        val scenario = gangerIntoABiggerCreature()
        scenario.seat("declineBadOptionalFight=false")
        scenario.run {
            play("ganger-chieftain")
            assertThat(p1.creatures.map { it.cardId }).doesNotContain("bumpsy")
        }
    }

    @Test
    fun `Drummernaut takes back the Giant worth replaying, not the Alpha one`() {
        val scenario = scenario {
            player1 {
                house(House.BROBNAR)
                inPlay("gargantes-scrapper")
                inPlay("ganger-chieftain")
                hand("drummernaut")
            }
            player2 {}
        }
        scenario.seat()
        scenario.run {
            play("drummernaut")
            assertThat(p1.hand).containsExactly("ganger-chieftain")
        }
    }
}
