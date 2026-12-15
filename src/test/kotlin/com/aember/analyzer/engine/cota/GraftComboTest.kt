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

class GraftComboTest {

    private val library = CoreCardLibrary.create()
    private val binate = PlayCardAction("binate-rupture")

    private fun choice(mine: Int, theirs: Int, overrides: String = "", vararg hand: String) = scenario {
        player1 {
            house(House.LOGOS)
            amber(mine)
            hand(*hand)
        }
        player2 { amber(theirs) }
    }.also { it.chooseHouse(House.LOGOS) }.let {
        val settings = AISettings().let { s -> if (overrides.isEmpty()) s else s.withOverrides(overrides) }
        TacticalAI(library, settings).choose(it.game, ActionGenerator(library).generate(it.game))
    }

    @Test
    fun `Binate Rupture goes first when Graft takes what the opponent has left`() {
        val hand = arrayOf("binate-rupture", "interdimensional-graft")
        assertThat(choice(1, 7, "", *hand)).isEqualTo(binate)
        assertThat(choice(1, 7, "graftCombo=false", *hand)).isNotEqualTo(binate)
    }

    @Test
    fun `without Graft the opponent is not doubled past us`() {
        assertThat(choice(1, 7, "", "binate-rupture", "mother")).isNotEqualTo(binate)
    }

    @Test
    fun `no free key for the opponent when it gets us none`() {
        // 3 becomes 6: they forge and nothing is left to take
        assertThat(choice(0, 3, "", "binate-rupture", "interdimensional-graft")).isNotEqualTo(binate)
    }
}
