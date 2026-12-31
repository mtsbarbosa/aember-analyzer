package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.house.HouseScorer
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.data.Offset
import org.junit.jupiter.api.Test

class HouseReadyCreatureAITest {

    private val library = CoreCardLibrary.create()

    @Test
    fun `a ready creature counts for less than a full reap and fight when choosing its house`() {
        val scenario = scenario {
            player1 { inPlay("mindworm"); inPlay("collector-worm") }
            player2 { }
        }
        fun score(settings: AISettings) = HouseScorer(AiContext(library, settings)).score(scenario.game, House.MARS).score

        val before = score(AISettings().withOverrides("houseReadyCreatureFactor=0.5"))

        // Two ready creatures, (reap + fight weight) x the factor each.
        assertThat(before - score(AISettings())).isCloseTo(0.8, Offset.offset(0.001))
    }
}
