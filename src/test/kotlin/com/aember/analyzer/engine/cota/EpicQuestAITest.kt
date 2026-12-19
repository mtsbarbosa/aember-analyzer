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

    // --- the stockpile plan (human Griffin logs): Epic Quest early, Sanctum cards archived, one big turn ---

    private val archivers = arrayOf("titan-librarian", "labwork", "dusk-chronicles")

    @Test
    fun `with archive power and six Sanctum cards in reach Epic Quest is played early onto its Knights`() {
        fun plays(overrides: String?): Boolean {
            val s = scenario {
                player1 {
                    house(House.SANCTUM); hand("epic-quest", "smite", "blinding-light", "healing-blast", "take-hostages"); inPlay("champion-anaphiel"); inPlay("champion-tabris")
                    deck(*archivers)
                }
                player2 { inPlay("troll") }
            }
            s.p1.activeHouse = House.SANCTUM
            val actions = ActionGenerator(library).generate(s.game)
                .filter { (it is PlayCardAction && it.cardId == "epic-quest") || it::class.simpleName in setOf("DiscardAction", "EndTurnAction") }
            val settings = if (overrides == null) AISettings() else AISettings().withOverrides(overrides)
            return TacticalAI(library, settings).choose(s.game, actions) is PlayCardAction
        }
        assertThat(plays(null)).isTrue()
        assertThat(plays("epicQuestPlan=false")).isFalse()
    }

    @Test
    fun `an archive effect hides a Sanctum card while the plan needs stock`() {
        val s = scenario {
            player1 {
                house(House.SHADOWS)
                hand("smite", "blinding-light", "urchin", "key-charge")
                artifact("epic-quest")
                deck(*archivers)
            }
            player2 { inPlay("troll") }
        }
        val ai = TacticalAI(library, AISettings())
        val pick = ai.chooseArchiveCard(s.game, s.p1, s.p1.hand.toList())
        assertThat(pick).isIn("smite", "blinding-light")
    }

    @Test
    fun `the archive waits for Sanctum, a ready artifact and the count`() {
        fun picksUp(archived: Int, house: House, ready: Boolean = true): Boolean {
            val s = scenario {
                player1 {
                    house(house)
                    hand("smite", "blinding-light", "healing-blast")
                    artifact("epic-quest", exhausted = !ready)
                    archives(*Array(archived) { "take-hostages" })
                    deck(*archivers)
                }
                player2 { inPlay("troll") }
            }
            s.p1.activeHouse = house
            return TacticalAI(library, AISettings()).chooseArchivePickup(s.game)
        }
        assertThat(picksUp(4, House.SANCTUM)).isTrue()
        assertThat(picksUp(3, House.SANCTUM)).isFalse()
        assertThat(picksUp(4, House.SHADOWS)).isFalse()
        assertThat(picksUp(4, House.SANCTUM, ready = false)).isFalse()
    }

    @Test
    fun `the wait ends when the opponent is about to win`() {
        val s = scenario {
            player1 {
                house(House.SANCTUM); hand("smite"); artifact("epic-quest"); archives("take-hostages"); deck(*archivers)
            }
            player2 { inPlay("troll") }
        }
        s.p1.activeHouse = House.SANCTUM
        s.p2.keys = 2
        assertThat(TacticalAI(library, AISettings()).chooseArchivePickup(s.game)).isTrue()
    }
}
