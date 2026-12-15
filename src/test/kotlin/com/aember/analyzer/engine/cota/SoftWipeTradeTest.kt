package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class SoftWipeTradeTest {

    private val library = CoreCardLibrary.create()
    private val testing = PlayCardAction("standardized-testing")

    private fun choice(overrides: String) = scenario {
        player1 {
            house(House.LOGOS)
            hand("standardized-testing")
            inPlay("dust-imp", 2)
            inPlay("dust-imp", 2)
        }
        player2 { inPlay("troll", 5) }
    }.also { it.chooseHouse(House.LOGOS) }.let {
        val settings = AISettings().let { s -> if (overrides.isEmpty()) s else s.withOverrides(overrides) }
        TacticalAI(library, settings).choose(it.game, ActionGenerator(library).generate(it.game))
    }

    @Test
    fun `two small creatures for one big one is not worth a wipe`() {
        assertThat(choice("")).isNotEqualTo(testing)
        assertThat(choice("wipeBodyValue=0.0")).isEqualTo(testing)
    }
}
