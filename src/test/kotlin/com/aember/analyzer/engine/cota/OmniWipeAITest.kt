package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.UseArtifactAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Key to Dis ("Omni: sacrifice, destroy each creature") is fired only on a board worth wiping. */
class OmniWipeAITest {

    private val library = CoreCardLibrary.create()

    private fun fires(ours: List<String>, theirs: List<String>, overrides: String? = null): Boolean {
        val s = scenario {
            player1 {
                house(House.DIS)
                artifact("key-to-dis")
                ours.forEach { inPlay(it) }
            }
            player2 { theirs.forEach { inPlay(it) } }
        }
        s.p1.activeHouse = House.DIS
        // Only the Omni against ending the turn: reaps and fights are not the question.
        val actions = ActionGenerator(library).generate(s.game)
            .filter { it is UseArtifactAction || it::class.simpleName == "EndTurnAction" }
        assertThat(actions).anyMatch { it is UseArtifactAction }
        val settings = if (overrides == null) AISettings() else AISettings().withOverrides(overrides)
        return TacticalAI(library, settings).choose(s.game, actions) is UseArtifactAction
    }

    private val big = listOf("troll", "bumpsy", "ganger-chieftain")

    @Test
    fun `fires into a board that is far ahead of ours`() {
        assertThat(fires(emptyList(), big)).isTrue()
    }

    @Test
    fun `not when the opponent has no creatures`() {
        assertThat(fires(listOf("troll"), emptyList())).isFalse()
    }

    @Test
    fun `not when our board is the bigger one`() {
        assertThat(fires(big, listOf("troll"))).isFalse()
    }

    @Test
    fun `switched off it fires whenever it can`() {
        assertThat(fires(big, listOf("troll"), "omniWipeGuard=false")).isTrue()
    }
}
