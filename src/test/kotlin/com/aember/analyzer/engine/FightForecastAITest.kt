package com.aember.analyzer.engine

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.FightUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** The tactical AI forecasts the real fight (elusive, Shadow Self redirect) instead of comparing printed power. */
class FightForecastAITest {

    private val library = CoreCardLibrary.create()

    private fun best(game: GameState, settings: AISettings = AISettings.DEFAULT): Action {
        game.activePlayer().activeHouse = House.BROBNAR
        return TacticalAI(library, settings).choose(game, ActionGenerator(library).generate(game))
    }

    private fun isFight(action: Action) = action is UseCreatureAction && action.useType is FightUse

    @Test
    fun `a lone attacker reaps instead of bouncing off an unused elusive creature`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll") }
            player2 { house(House.SHADOWS); inPlay("magda-the-rat") }
        }
        assertThat(isFight(best(s.game))).isFalse()
        // The old raw-power scoring took the "kill".
        assertThat(isFight(best(s.game, AISettings.DEFAULT.withOverrides("fightForecast=false")))).isTrue()
    }

    @Test
    fun `a used elusive no longer protects the creature`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll") }
            player2 { house(House.SHADOWS); inPlay("magda-the-rat") }
        }
        s.p2.creatures.first().elusiveUsed = true
        assertThat(isFight(best(s.game))).isTrue()
    }

    @Test
    fun `no suicide fight just because the opponent has more creatures`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll") }
            player2 { house(House.SANCTUM); inPlay("champion-anaphiel", power = 9); inPlay("urchin"); inPlay("dust-imp") }
        }
        assertThat(isFight(best(s.game))).isFalse()
    }

    @Test
    fun `the side with more creatures trades them off`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll", power = 3); inPlay("urchin"); inPlay("dust-imp"); inPlay("silvertooth") }
            player2 { house(House.LOGOS); inPlay("doc-bookton", power = 3) }
        }
        assertThat(isFight(best(s.game))).isTrue()
        assertThat(isFight(best(s.game, AISettings.DEFAULT.withOverrides("fightBoardAhead=false")))).isFalse()
    }

    @Test
    fun `the outnumbered side reaps instead of trading`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll", power = 3) }
            player2 { house(House.SANCTUM); inPlay("doc-bookton", power = 3); inPlay("urchin"); inPlay("dust-imp"); inPlay("silvertooth") }
        }
        assertThat(isFight(best(s.game))).isFalse()
        assertThat(isFight(best(s.game, AISettings.DEFAULT.withOverrides("fightBoardAhead=false")))).isTrue()
    }

    @Test
    fun `a fight that neither kills nor pays is not taken over a reap`() {
        // Ether Spider deals no fight damage and captures the reap, so the old free value of a chip fight beat it.
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll", power = 3) }
            player2 { house(House.MARS); inPlay("ether-spider") }
        }
        assertThat(isFight(best(s.game))).isFalse()
        assertThat(isFight(best(s.game, AISettings.DEFAULT.withOverrides("fightPayoffOnly=false")))).isTrue()
    }

    @Test
    fun `killing Harbinger of Doom is not worth losing the bigger board`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll"); inPlay("troll") }
            player2 { house(House.DIS); inPlay("harbinger-of-doom") }
        }
        assertThat(isFight(best(s.game))).isFalse()
        assertThat(isFight(best(s.game, AISettings.DEFAULT.withOverrides("wipeOnDeathAware=false")))).isTrue()
    }

    @Test
    fun `Harbinger of Doom is killed when the wipe favours us`() {
        // Power 6 gets through its 3 armor; the enemy trolls are too big to attack, so the fight is for the wipe.
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll", power = 6) }
            player2 { house(House.DIS); inPlay("harbinger-of-doom"); inPlay("troll"); inPlay("troll"); inPlay("troll") }
        }
        assertThat(targetOf(best(s.game), s.game)).isEqualTo("harbinger-of-doom")
    }

    private fun targetOf(action: Action, game: GameState): String? {
        val fight = (action as? UseCreatureAction)?.useType as? FightUse ?: return null
        return game.opponent().creatures.find { it.instanceId == fight.targetInstanceId }?.cardId
    }

    @Test
    fun `a chip fight stays when another fighter can finish the target`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll", power = 4); inPlay("troll", power = 4) }
            player2 { house(House.MARS); inPlay("ether-spider") }
        }
        assertThat(isFight(best(s.game))).isTrue()
    }

    @Test
    fun `a Reassembling Automaton with another creature beside it is not attacked as a kill`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll"); inPlay("troll"); inPlay("troll"); inPlay("troll") }
            player2 { house(House.LOGOS); inPlay("reassembling-automaton"); inPlay("dust-pixie", power = 12) }
        }
        val aware = AISettings.DEFAULT.withOverrides("rebuildAware=true")
        assertThat(targetOf(best(s.game, aware), s.game)).isNotEqualTo("reassembling-automaton")
        assertThat(targetOf(best(s.game, AISettings.DEFAULT.withOverrides("rebuildAware=false")), s.game))
            .isEqualTo("reassembling-automaton")
    }

    @Test
    fun `a lone Reassembling Automaton can be killed`() {
        val s = scenario {
            player1 { house(House.BROBNAR); inPlay("troll"); inPlay("troll"); inPlay("troll"); inPlay("troll") }
            player2 { house(House.LOGOS); inPlay("reassembling-automaton") }
        }
        val aware = AISettings.DEFAULT.withOverrides("rebuildAware=true")
        assertThat(targetOf(best(s.game, aware), s.game)).isEqualTo("reassembling-automaton")
    }
}
