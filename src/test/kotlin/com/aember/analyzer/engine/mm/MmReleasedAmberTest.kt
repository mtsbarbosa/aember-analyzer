package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.use.FightScorer
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.FightUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.data.Offset
import org.junit.jupiter.api.Test

/** An attacker that dies gives the amber on it back to the opponent. */
class MmReleasedAmberTest {

    private val library = CoreCardLibrary.create()

    private fun fight(s: Scenario, spec: String): Double {
        s.p1.activeHouse = House.SANCTUM
        val action = ActionGenerator(library).generate(s.game)
            .filterIsInstance<UseCreatureAction>().single { it.useType is FightUse }
        val settings = AISettings.DEFAULT.withOverrides(spec)
        return FightScorer(AiContext(library, settings)).score(s.game, action).score
    }

    private fun position(held: Int) = scenario {
        player1 { house(House.SANCTUM); inPlay("lieutenant-gorvenal") }
        player2 { amber = 2; inPlay("titan-mechanic") }
    }.also { it.p1.creatures.single().capturedAmber = held }

    @Test
    fun `a dying attacker costs the amber it gives back`() {
        val s = position(held = 2)
        assertThat(fight(s, "releasedAmberWeight=0") - fight(s, "releasedAmberWeight=1.5"))
            .isEqualTo(3.0, Offset.offset(1e-9))
    }

    @Test
    fun `an attacker with no amber costs nothing extra`() {
        val s = position(held = 0)
        assertThat(fight(s, "releasedAmberWeight=1.5")).isEqualTo(fight(s, "releasedAmberWeight=0"))
    }
}
