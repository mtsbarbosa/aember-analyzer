package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.house.HouseScorer
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

/** How much a ready artifact pulls the house choice (HouseSettings). */
class ArtifactHouseWeightTest {

    private val library = CoreCardLibrary.create()

    private fun sanctumScore(artifact: String?, settings: AISettings = AISettings()): Double {
        val s = scenario {
            player1 { house(House.SANCTUM); artifact?.let { artifact(it) } }
            player2 { house(House.DIS) }
        }
        return HouseScorer(AiContext(library, settings)).score(s.game, House.SANCTUM).score
    }

    @Test
    fun `a ready artifact counts half an action ability`() {
        val full = AISettings().withOverrides("houseArtifactFactor=1.0")
        val gain = sanctumScore("epic-quest") - sanctumScore(null)
        assertThat(gain).isPositive()
        assertThat(sanctumScore("epic-quest", full) - sanctumScore(null)).isCloseTo(gain * 2, within(1e-9))
    }

    @Test
    fun `a support artifact is no reason to choose its house`() {
        assertThat(sanctumScore("hallowed-shield")).isEqualTo(sanctumScore(null))
        val counted = AISettings().withOverrides("houseSupportArtifacts=false")
        assertThat(sanctumScore("hallowed-shield", counted)).isGreaterThan(sanctumScore(null))
    }
}
