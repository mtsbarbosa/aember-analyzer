package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Blinding Light names the house that costs them most and us least, not the house with the most creatures. */
class StunHouseAITest {

    private val library = CoreCardLibrary.create()

    /** Plays Blinding Light with the AI's chooser wired; returns (own stunned, enemy stunned) creature ids. */
    private fun play(settings: AISettings): Pair<List<String>, List<String>> {
        val s = scenario {
            player1 {
                house(House.SANCTUM)
                hand("blinding-light")
                inPlay("titan-librarian")
                inPlay("brain-eater")
            }
            player2 {
                inPlay("umbra")
                inPlay("nexus")
                inPlay("eyegor")
            }
        }
        val ai = TacticalAI(library, settings)
        s.game.stunHouseChooser = { p -> ai.chooseStunHouse(s.game, p) }
        s.play("blinding-light")
        return s.p1.creatures.filter { it.stun }.map { it.cardId } to s.p2.creatures.filter { it.stun }.map { it.cardId }
    }

    @Test
    fun `names the house that hits only their creatures`() {
        val (own, enemy) = play(AISettings())
        assertThat(own).isEmpty()
        assertThat(enemy).containsExactlyInAnyOrder("umbra", "nexus")
    }

    @Test
    fun `switched off it takes the house with most creatures and stuns ours`() {
        val (own, _) = play(AISettings().withOverrides("stunHouseSmart=false"))
        assertThat(own).isNotEmpty()
    }
}
