package com.aember.analyzer.engine.wc

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.house.HouseSituation
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** While the opponent's amber cannot be stolen, a card that only steals is no reason to choose its house. */
class BlockedStealHouseAITest {

    private fun notes(card: String, odoacAmber: Int, on: Boolean = true, house: House = House.SHADOWS): String {
        val library = CoreCardLibrary.create()
        val s = scenario {
            player1 {
                house(house)
                hand(card)
            }
            player2 {
                amber(8)
                inPlay("odoac-the-patrician", capturedAmber = odoacAmber)
            }
        }
        // In a match the flag is refreshed after every action; a scenario board has had none yet.
        EffectRegistry.recalculate(library, s.game)
        val settings = AISettings().withOverrides("blockedStealHouse=$on")
        return HouseSituation(AiContext(library, settings)).read(s.game, house).second
    }

    @Test
    fun `a steal is denial while Odoac holds no amber`() {
        assertThat(notes("routine-job", odoacAmber = 0)).contains("deny+")
        assertThat(notes("too-much-to-protect", odoacAmber = 0)).contains("steal+")
    }

    @Test
    fun `a steal denies nothing while Odoac holds amber`() {
        assertThat(notes("routine-job", odoacAmber = 1)).doesNotContain("deny+")
        assertThat(notes("too-much-to-protect", odoacAmber = 1)).doesNotContain("steal+")
    }

    @Test
    fun `a capture still denies while steals are blocked`() {
        assertThat(notes("charette", odoacAmber = 1, house = House.DIS)).contains("deny+")
    }

    @Test
    fun `switched off the blocked steal counts as before`() {
        assertThat(notes("routine-job", odoacAmber = 1, on = false)).contains("deny+")
        assertThat(notes("too-much-to-protect", odoacAmber = 1, on = false)).contains("steal+")
    }
}
