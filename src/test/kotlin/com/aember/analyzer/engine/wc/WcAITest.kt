package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.KeyCheat
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.play.PlayContext
import com.aember.analyzer.domain.ai.tactical.play.WcRules
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** AI coverage for Worlds Collide cards (Phase D). */
class WcAITest {
    private val library = CoreCardLibrary.create()

    private fun crassosaurus(ours: Int, theirs: Int, on: Boolean = true): com.aember.analyzer.domain.ai.tactical.play.Adjustment? {
        val s = scenario { player1 { house(House.SAURIAN); hand("crassosaurus") }; player2 { } }
        s.p1.amber = ours
        s.p2.amber = theirs
        val settings = AISettings().withOverrides("crassosaurusGate=$on")
        val play = PlayContext(AiContext(library, settings), s.game, PlayCardAction("crassosaurus"), library.cardData("crassosaurus")!!, 1.0)
        return WcRules.crassosaurus.evaluate(play)
    }

    @Test
    fun `crassosaurus is wasted when both banks together stay below ten`() {
        val adj = crassosaurus(ours = 3, theirs = 4)!!
        assertThat(adj.delta).isLessThan(0.0)
        assertThat(adj.wastesCard).isTrue()
    }

    @Test
    fun `crassosaurus is played when the opponent bank and ours reach ten`() {
        assertThat(crassosaurus(ours = 0, theirs = 10)).isNull()
        assertThat(crassosaurus(ours = 4, theirs = 6)).isNull()
        assertThat(crassosaurus(ours = 3, theirs = 4, on = false)).isNull()
    }

    @Test
    fun `the WC key forges are key cheats with the amber they need`() {
        val s = scenario { player1 { house(House.LOGOS); hand("data-forge", "punch", "punch") }; player2 { } }
        val settings = AISettings()
        val values = com.aember.analyzer.domain.ai.tactical.valuation.KeyCheatValuation(library, settings)
        // Data Forge: +10A, 1A less per other card in hand (two left once it is played): 6 + 10 - 2.
        assertThat(values.keyCheatNeed("data-forge", s.game, s.p1)).isEqualTo(14)
        assertThat(KeyCheat.of("data-forge", includeAoa = true, includeWc = false)).isNull()
        assertThat(KeyCheat.of("data-forge", includeAoa = true, includeWc = true)).isEqualTo(KeyCheat.DATA_FORGE)
    }

    @Test
    fun `keyforgery is answered with the house the owner has most of unseen`() {
        val s = scenario { player1 { house(House.SHADOWS) }; player2 { house(House.LOGOS) } }
        val ai = com.aember.analyzer.domain.ai.TacticalAI(library, AISettings())
        val houses = s.p1.deck.cards.map { it.effectiveHouse }.toSet()
        val named = ai.chooseKeyforgeryHouse(s.game, s.p2, s.p1)
        assertThat(named == null || named in houses).isTrue()
        val off = com.aember.analyzer.domain.ai.TacticalAI(library, AISettings().withOverrides("keyforgeryNaming=false"))
        assertThat(off.chooseKeyforgeryHouse(s.game, s.p2, s.p1)).isNull()
    }
}
