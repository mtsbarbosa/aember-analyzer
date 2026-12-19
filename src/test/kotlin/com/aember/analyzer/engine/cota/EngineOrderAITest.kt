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

/** Titan Librarian off a flank, Professor Sutterkin after the creatures, and the archive released for Blinding Light. */
class EngineOrderAITest {

    private val library = CoreCardLibrary.create()
    private val archivers = arrayOf("labwork", "dusk-chronicles")

    @Test
    fun `a creature is played onto the flank where Titan Librarian stands`() {
        fun side(overrides: String?): Int {
            val s = scenario {
                player1 { house(House.LOGOS); hand("eyegor"); inPlay("jargogle"); inPlay("titan-librarian") }
                player2 { inPlay("troll") }
            }
            s.p1.activeHouse = House.LOGOS
            val plays = ActionGenerator(library).generate(s.game).filterIsInstance<PlayCardAction>().filter { it.cardId == "eyegor" }
            val settings = if (overrides == null) AISettings() else AISettings().withOverrides(overrides)
            val choice = TacticalAI(library, settings).choose(s.game, plays) as PlayCardAction
            return choice.placementIndex
        }
        // Titan Librarian is the last creature (right flank): the cover goes on the right.
        assertThat(side(null)).isGreaterThan(0)
        assertThat(side("offFlankEngine=false")).isLessThanOrEqualTo(0)
    }

    @Test
    fun `Titan Librarian is played before the creature that covers it`() {
        val s = scenario {
            player1 { house(House.LOGOS); hand("titan-librarian", "eyegor"); inPlay("jargogle") }
            player2 { inPlay("troll") }
        }
        s.p1.activeHouse = House.LOGOS
        val plays = ActionGenerator(library).generate(s.game).filterIsInstance<PlayCardAction>()
        val choice = TacticalAI(library, AISettings()).choose(s.game, plays) as PlayCardAction
        assertThat(choice.cardId).isEqualTo("titan-librarian")
    }

    @Test
    fun `a Logos creature is played before Professor Sutterkin reaps`() {
        fun first(overrides: String?): String {
            val s = scenario {
                player1 { house(House.LOGOS); hand("eyegor", "jargogle"); inPlay("professor-sutterkin"); inPlay("professor-sutterkin") }
                player2 { inPlay("troll") }
            }
            s.p1.activeHouse = House.LOGOS
            val settings = if (overrides == null) AISettings() else AISettings().withOverrides(overrides)
            val actions = ActionGenerator(library).generate(s.game)
            val choice = TacticalAI(library, settings).choose(s.game, actions)
            return choice::class.simpleName ?: ""
        }
        assertThat(first(null)).isEqualTo("PlayCardAction")
    }

    @Test
    fun `the archive is taken when it holds a Blinding Light worth playing against a big board`() {
        fun picksUp(enemies: Int): Boolean {
            val s = scenario {
                player1 {
                    house(House.SANCTUM); hand("smite"); artifact("epic-quest"); archives("blinding-light", "take-hostages")
                    deck(*archivers)
                }
                player2 { repeat(enemies) { inPlay("troll") } }
            }
            s.p1.activeHouse = House.SANCTUM
            return TacticalAI(library, AISettings()).chooseArchivePickup(s.game)
        }
        assertThat(picksUp(5)).isTrue()
        assertThat(picksUp(0)).isFalse()
    }
}
