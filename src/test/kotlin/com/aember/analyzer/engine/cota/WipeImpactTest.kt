package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.SituationalTag
import com.aember.analyzer.domain.ai.tactical.valuation.WipeValuation
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Wipe valuation judges the creatures a card really hits (filtered wipes are "soft"). */
class WipeImpactTest {

    private val library = CoreCardLibrary.create()
    private val valuation = WipeValuation(library, AISettings.DEFAULT)

    @Test
    fun `Save the Pack only counts damaged creatures and favors us when only the enemy is damaged`() {
        val s = scenario {
            player1 { inPlay("troll"); inPlay("bumpsy") }
            player2 { inPlay("krump", damage = 2); inPlay("tunk") }
        }
        val (enemy, own) = valuation.wipeImpact("save-the-pack", s.game)!!
        assertThat(own).isEqualTo(0.0)
        assertThat(enemy).isGreaterThan(0.0)
        assertThat(valuation.wipeDelta(s.game, SituationalTag.WIPE_SOFT, "save-the-pack")).isGreaterThan(0.0)
    }

    @Test
    fun `Save the Pack has no impact on an undamaged board`() {
        val s = scenario {
            player1 { inPlay("troll") }
            player2 { inPlay("krump") }
        }
        val (enemy, own) = valuation.wipeImpact("save-the-pack", s.game)!!
        assertThat(enemy).isEqualTo(0.0)
        assertThat(own).isEqualTo(0.0)
    }

    @Test
    fun `Gateway to Dis hits both whole boards`() {
        val s = scenario {
            player1 { inPlay("troll") }
            player2 { inPlay("krump") }
        }
        val (enemy, own) = valuation.wipeImpact("gateway-to-dis", s.game)!!
        assertThat(enemy).isGreaterThan(0.0)
        assertThat(own).isGreaterThan(0.0)
    }

    @Test
    fun `filtered wipes are soft and only Gateway to Dis stays full`() {
        assertThat(valuation.tagFor("save-the-pack")).isEqualTo(SituationalTag.WIPE_SOFT)
        assertThat(valuation.tagFor("coward-s-end")).isEqualTo(SituationalTag.WIPE_SOFT)
        assertThat(valuation.tags.filterValues { it == SituationalTag.WIPE_FULL }.keys)
            .containsExactlyInAnyOrder("gateway-to-dis", "unlocked-gateway")
    }
}
