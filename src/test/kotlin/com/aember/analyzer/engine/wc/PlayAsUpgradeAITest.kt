package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.DiscardAction
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class PlayAsUpgradeAITest {
    private val library = CoreCardLibrary.create()
    private val filler = List(10) { "dust-pixie" }.toTypedArray()

    private fun choice(overrides: String, quixxle: Boolean): Action {
        val s = scenario {
            player1 { house(House.STAR_ALLIANCE); hand("explo-rover"); inPlay("troll"); inPlay("krump"); deck(*filler) }
            player2 { if (quixxle) artifact("quixxle-stone"); deck(*filler) }
        }
        s.chooseHouse(House.STAR_ALLIANCE)
        val settings = if (overrides.isEmpty()) AISettings() else AISettings().withOverrides(overrides)
        return TacticalAI(library, settings).choose(s.game, ActionGenerator(library).generate(s.game))
    }

    @Test
    fun `explo-rover is played as a creature when it can be`() {
        val chosen = choice("", quixxle = false) as PlayCardAction
        assertThat(chosen.cardId).isEqualTo("explo-rover")
        assertThat(chosen.asUpgrade).isFalse()
    }

    @Test
    fun `explo-rover is played as an upgrade instead of discarded when Quixxle Stone stops creatures`() {
        val chosen = choice("", quixxle = true) as? PlayCardAction
        assertThat(chosen?.asUpgrade).isTrue()
        assertThat(choice("playAsUpgrade=false", quixxle = true)).isInstanceOf(DiscardAction::class.java)
    }
}
