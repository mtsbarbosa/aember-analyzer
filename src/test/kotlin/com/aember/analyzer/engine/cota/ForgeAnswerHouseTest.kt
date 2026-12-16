package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.house.HouseSituation
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ForgeAnswerHouseTest {

    private fun notes(house: House, card: String, theirs: Int, ours: Int = 0, mars: Int = 0, on: Boolean = true): String {
        val s = scenario {
            player1 {
                house(House.DIS, House.MARS, House.SHADOWS)
                hand(card)
                amber(ours)
                repeat(mars) { inPlay("zorg") }
            }
            player2 {
                amber(theirs)
                inPlay("troll")
            }
        }
        val settings = AISettings().withOverrides("houseForgeAnswers=$on")
        return HouseSituation(AiContext(CoreCardLibrary.create(), settings)).read(s.game, house).second
    }

    @Test
    fun `Drumble is an answer from 7 amber`() {
        assertThat(notes(House.DIS, "drumble", theirs = 7)).contains("answer+")
        assertThat(notes(House.DIS, "drumble", theirs = 6)).doesNotContain("answer+")
    }

    @Test
    fun `no bonus while the opponent cannot forge`() {
        assertThat(notes(House.MARS, "shatter-storm", theirs = 5, ours = 4)).doesNotContain("answer+")
    }

    @Test
    fun `Shatter Storm needs enough amber of our own`() {
        assertThat(notes(House.MARS, "shatter-storm", theirs = 8, ours = 1)).contains("answer+")
        assertThat(notes(House.MARS, "shatter-storm", theirs = 8, ours = 0)).doesNotContain("answer+")
    }

    @Test
    fun `Hypnotic Command needs enough Mars creatures`() {
        assertThat(notes(House.MARS, "hypnotic-command", theirs = 7, mars = 2)).contains("answer+")
        assertThat(notes(House.MARS, "hypnotic-command", theirs = 7, mars = 1)).doesNotContain("answer+")
    }

    @Test
    fun `an answer only counts for its own house`() {
        assertThat(notes(House.SHADOWS, "drumble", theirs = 9)).doesNotContain("answer+")
    }

    @Test
    fun `switched off there is no bonus`() {
        assertThat(notes(House.DIS, "drumble", theirs = 9, on = false)).doesNotContain("answer+")
    }
}
