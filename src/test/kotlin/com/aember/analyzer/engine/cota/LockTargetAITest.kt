package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.tactical.valuation.CreatureValuation
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

/** Creatures that lock the opponent while in play are worth more than their body, by their tag's level. */
class LockTargetAITest {

    private fun lockWorth(cardId: String): Double {
        val s = scenario {
            player1 { house(House.DIS) }
            player2 { inPlay(cardId) }
        }
        val creature = s.p2.creatures.single()
        fun worth(on: Boolean) =
            CreatureValuation(CoreCardLibrary.create(), AISettings().withOverrides("lockTargets=$on")).creatureWorth(creature)
        return worth(true) - worth(false)
    }

    @Test
    fun `each lock is worth its own level`() {
        assertThat(lockWorth("ember-imp")).isCloseTo(2.5, within(1e-9))
        assertThat(lockWorth("barrister-joya")).isCloseTo(1.0, within(1e-9))
        assertThat(lockWorth("succubus")).isCloseTo(1.0, within(1e-9))
        assertThat(lockWorth("tentacus")).isCloseTo(0.5, within(1e-9))
        assertThat(lockWorth("restringuntus")).isCloseTo(2.5, within(1e-9))
    }

    @Test
    fun `a creature that locks nobody gets nothing`() {
        assertThat(lockWorth("troll")).isZero()
    }

    @Test
    fun `Grommid locks its own side, so it is not a lock target`() {
        assertThat(lockWorth("grommid")).isZero()
    }

    @Test
    fun `Streke lost its A-B and is not tagged`() {
        assertThat(lockWorth("streke")).isZero()
    }
}
