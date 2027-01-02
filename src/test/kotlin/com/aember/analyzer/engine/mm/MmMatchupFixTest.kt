package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.house.HouseScorer
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.FightUse
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** AI faults read from the Xuxa against Gavras games (batch 172). */
class MmMatchupFixTest {

    private val library = CoreCardLibrary.create()

    private fun best(game: GameState, house: House, settings: AISettings): Action {
        game.activePlayer().activeHouse = house
        return TacticalAI(library, settings).choose(game, ActionGenerator(library).generate(game))
    }

    private fun with(spec: String) = AISettings.DEFAULT.withOverrides(spec)

    private fun situation(game: GameState, house: House, settings: AISettings) =
        HouseScorer(AiContext(library, settings)).score(game, house).situation

    private fun playsCard(action: Action, cardId: String) = action is PlayCardAction && action.cardId == cardId

    private fun fights(action: Action) = action is UseCreatureAction && action.useType is FightUse

    @Test
    fun `effervescent principle is credited for taking their forge`() {
        val deny = with("halvingDenyKeepsOwnKey=false")
        val s = scenario {
            player1 { house(House.LOGOS); amber = 2; hand("effervescent-principle") }
            player2 { amber = 8 }
        }
        assertThat(situation(s.game, House.LOGOS, deny)).contains("deniesForge")
        assertThat(situation(s.game, House.LOGOS, with("halvingDenyForge=0"))).doesNotContain("deniesForge")

        val keepsTheirs = scenario {
            player1 { house(House.LOGOS); hand("effervescent-principle") }
            player2 { amber = 14 }
        }
        assertThat(situation(keepsTheirs.game, House.LOGOS, deny)).doesNotContain("deniesForge")

        val costsOurs = scenario {
            player1 { house(House.LOGOS); hand("effervescent-principle") }
            player2 { amber = 8 }
        }
        // Set after the setup, which would forge with it.
        costsOurs.p1.amber = 7
        assertThat(situation(costsOurs.game, House.LOGOS, deny)).contains("deniesForge")
        val keep = AISettings.DEFAULT
        assertThat(situation(costsOurs.game, House.LOGOS, keep)).doesNotContain("deniesForge")
        costsOurs.p2.keys = 2
        assertThat(situation(costsOurs.game, House.LOGOS, keep)).contains("deniesForge")
    }

    @Test
    fun `a house that reaches the winning key is worth more`() {
        val s = scenario {
            player1 { house(House.UNTAMED); amber = 4; keys = 2; inPlay("keyfrog"); inPlay("bumblebird") }
        }
        fun score(settings: AISettings) = HouseScorer(AiContext(library, settings)).score(s.game, House.UNTAMED).score
        val off = with("houseWinningKeyBonus=0")
        assertThat(score(AISettings.DEFAULT) - score(off)).isEqualTo(2.0, org.assertj.core.data.Offset.offset(1e-9))
        s.p1.keys = 1
        assertThat(score(AISettings.DEFAULT)).isEqualTo(score(off))
    }

    @Test
    fun `a wipe is not spent on the empty boards of the first turn`() {
        val s = scenario {
            player1 { house(House.UNTAMED); hand("lost-in-the-woods", "keyfrog") }
        }
        assertThat(s.game.turn).isEqualTo(1)
        assertThat(playsCard(best(s.game, House.UNTAMED, with("openingWipePenalty=0")), "lost-in-the-woods")).isTrue()
        assertThat(playsCard(best(s.game, House.UNTAMED, AISettings.DEFAULT), "keyfrog")).isTrue()
    }

    @Test
    fun `keyfrog attacks to die once a key can be paid`() {
        val frog = AISettings.DEFAULT
        val s = scenario {
            player1 { house(House.UNTAMED); inPlay("keyfrog") }
            player2 { inPlay("troll") }
        }
        s.p1.amber = 6
        assertThat(fights(best(s.game, House.UNTAMED, with("deathForgeWeight=0")))).isFalse()
        assertThat(fights(best(s.game, House.UNTAMED, frog))).isTrue()
        s.p1.amber = 4
        assertThat(fights(best(s.game, House.UNTAMED, frog))).isFalse()
    }
}
