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

/** Epic Quest archives our own Knights: it is not played onto a board of them. */
class EpicQuestAITest {

    private val library = CoreCardLibrary.create()

    private fun playsEpicQuest(knights: List<String>, overrides: String? = null): Boolean {
        val s = scenario {
            player1 {
                house(House.SANCTUM)
                hand("epic-quest")
                knights.forEach { inPlay(it) }
            }
            player2 { inPlay("troll") }
        }
        s.p1.activeHouse = House.SANCTUM
        val actions = ActionGenerator(library).generate(s.game)
            .filter { (it is PlayCardAction && it.cardId == "epic-quest") || it::class.simpleName in setOf("DiscardAction", "EndTurnAction") }
        val settings = if (overrides == null) AISettings() else AISettings().withOverrides(overrides)
        val choice = TacticalAI(library, settings).choose(s.game, actions)
        return choice is PlayCardAction
    }

    @Test
    fun `not played onto a board of its Knights`() {
        assertThat(playsEpicQuest(listOf("champion-anaphiel", "champion-tabris", "bulwark"))).isFalse()
    }

    @Test
    fun `switched off it is played anyway`() {
        assertThat(playsEpicQuest(listOf("champion-anaphiel", "champion-tabris", "bulwark"), "archiveOwnGuard=false")).isTrue()
    }

    @Test
    fun `not played with no Knights either, its Omni cannot fire`() {
        assertThat(playsEpicQuest(emptyList())).isFalse()
    }

    @Test
    fun `played when seven Sanctum cards are in hand`() {
        val s = scenario {
            player1 {
                house(House.SANCTUM)
                hand("epic-quest", "blinding-light", "blinding-light", "blinding-light", "smite", "healing-blast", "take-hostages")
            }
            player2 { inPlay("troll") }
        }
        s.p1.activeHouse = House.SANCTUM
        val actions = ActionGenerator(library).generate(s.game)
            .filter { (it is PlayCardAction && it.cardId == "epic-quest") || it::class.simpleName in setOf("DiscardAction", "EndTurnAction") }
        assertThat(TacticalAI(library, AISettings()).choose(s.game, actions)).isInstanceOf(PlayCardAction::class.java)
    }

    @Test
    fun `its Omni is used only when the Sanctum count is met`() {
        fun uses(played: Int): Boolean {
            val s = scenario {
                player1 { house(House.SANCTUM); artifact("epic-quest") }
                player2 { inPlay("troll") }
            }
            s.p1.activeHouse = House.SANCTUM
            s.p1.cardsPlayedThisTurnByHouse[House.SANCTUM] = played
            val actions = ActionGenerator(library).generate(s.game)
                .filter { it is com.aember.analyzer.domain.engine.action.UseArtifactAction || it::class.simpleName == "EndTurnAction" }
            return TacticalAI(library, AISettings()).choose(s.game, actions) is com.aember.analyzer.domain.engine.action.UseArtifactAction
        }
        assertThat(uses(3)).isFalse()
        assertThat(uses(7)).isTrue()
    }
}
