package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionAbilityUse
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.UseArtifactAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** The AI's handling of the cards found in the Xuxa review (batch 163). */
class MmComboAITest {

    private val library = CoreCardLibrary.create()

    private fun best(game: GameState, house: House, settings: AISettings = AISettings.DEFAULT): Action {
        game.activePlayer().activeHouse = house
        return TacticalAI(library, settings).choose(game, ActionGenerator(library).generate(game))
    }

    private fun usesAction(action: Action) = action is UseCreatureAction && action.useType is ActionAbilityUse

    @Test
    fun `even ivan steals instead of reaping while the opponent's amber is even`() {
        val even = scenario {
            player1 { house(House.LOGOS); inPlay("even-ivan") }
            player2 { amber = 4 }
        }
        assertThat(usesAction(best(even.game, House.LOGOS))).isTrue()
        assertThat(usesAction(best(even.game, House.LOGOS, AISettings.DEFAULT.withOverrides("conditionalSteals=false")))).isFalse()

        val odd = scenario {
            player1 { house(House.LOGOS); inPlay("even-ivan") }
            player2 { amber = 3 }
        }
        assertThat(usesAction(best(odd.game, House.LOGOS))).isFalse()
    }

    @Test
    fun `fission bloom waits for a card with bonus icons and then goes first`() {
        val icons = scenario {
            player1 { house(House.LOGOS); artifact("fission-bloom"); hand("lethologica") }
        }
        assertThat(best(icons.game, House.LOGOS)).isInstanceOf(UseArtifactAction::class.java)

        val none = scenario {
            player1 { house(House.LOGOS); artifact("fission-bloom"); hand("causal-loop") }
        }
        assertThat(best(none.game, House.LOGOS)).isInstanceOf(PlayCardAction::class.java)
    }

    @Test
    fun `exile is not used to give away a creature for its amber`() {
        val s = scenario {
            player1 { house(House.SAURIAN); inPlay("galeatops"); hand("exile") }
        }
        assertThat(best(s.game, House.SAURIAN)).isNotInstanceOf(PlayCardAction::class.java)

        val forging = scenario {
            player1 { house(House.SAURIAN); amber = 5; inPlay("galeatops", exhausted = true); hand("exile") }
        }
        assertThat(best(forging.game, House.SAURIAN)).isInstanceOf(PlayCardAction::class.java)
    }
}
