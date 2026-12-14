package com.aember.analyzer.engine.aoa

import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Alpha cards go first, Omega cards last (AISettings.alphaOmegaOrder). */
class AlphaOmegaAITest {

    private val library = CoreCardLibrary.create()

    private fun choose(s: Scenario, house: House): Action {
        s.game.activePlayer().activeHouse = house
        return TacticalAI(library).choose(s.game, ActionGenerator(library).generate(s.game))
    }

    @Test
    fun `an alpha card is played before reaping`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("urchin"); hand("sucker-punch") }
            player2 { house(House.DIS); inPlay("troll") }
        }
        assertThat(choose(s, House.SHADOWS)).isEqualTo(PlayCardAction("sucker-punch"))
    }

    @Test
    fun `swindle is taken over one reap when there is amber to steal`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("urchin"); hand("swindle") }
            player2 { house(House.DIS); amber(4) }
        }
        assertThat(choose(s, House.SHADOWS)).isEqualTo(PlayCardAction("swindle"))
    }

    @Test
    fun `swindle is not worth a turn with nothing to steal`() {
        val s = scenario {
            player1 { house(House.SHADOWS); inPlay("urchin"); hand("swindle") }
            player2 { house(House.DIS) }
        }
        assertThat(choose(s, House.SHADOWS)).isInstanceOf(UseCreatureAction::class.java)
    }

    @Test
    fun `an omega wipe waits for the reap`() {
        val s = scenario {
            player1 { house(House.DIS); inPlay("urchin"); inPlay("ember-imp"); hand("unlocked-gateway") }
            player2 { house(House.BROBNAR); repeat(3) { inPlay("troll") } }
        }
        assertThat(choose(s, House.DIS)).isInstanceOf(UseCreatureAction::class.java)
    }
}
