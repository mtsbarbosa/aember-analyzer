package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.play.AmberRules
import com.aember.analyzer.domain.ai.tactical.play.PlayContext
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

/** Doorstep to Heaven ("each player with 6 or more amber is reduced to 5") is played at once while it favours us. */
class DoorstepAITest {

    private val library = CoreCardLibrary.create()

    private fun bonus(ours: Int, theirs: Int, on: Boolean = true, card: String = "doorstep-to-heaven"): Double {
        val s = scenario {
            player1 {
                house(House.SANCTUM)
                hand(card)
                amber(ours)
            }
            player2 { amber(theirs) }
        }
        s.p1.amber = ours
        s.p2.amber = theirs
        val settings = AISettings().withOverrides("doorstepEager=$on,doorstepBonusPerPoint=1.0")
        val play = PlayContext(AiContext(library, settings), s.game, PlayCardAction(card), library.cardData(card)!!, 1.0)
        return AmberRules.capBoth.evaluate(play)?.delta ?: 0.0
    }

    @Test
    fun `the bonus grows with how much more they lose`() {
        assertThat(bonus(ours = 3, theirs = 6)).isCloseTo(1.0, within(1e-9))
        assertThat(bonus(ours = 3, theirs = 8)).isCloseTo(3.0, within(1e-9))
        assertThat(bonus(ours = 7, theirs = 9)).isCloseTo(2.0, within(1e-9))
    }

    @Test
    fun `the bonus is capped`() {
        assertThat(bonus(ours = 0, theirs = 15)).isCloseTo(4.0, within(1e-9))
    }

    @Test
    fun `no bonus and no penalty when it does nothing, is even or hurts us`() {
        assertThat(bonus(ours = 4, theirs = 5)).isZero()
        assertThat(bonus(ours = 8, theirs = 8)).isZero()
        assertThat(bonus(ours = 10, theirs = 6)).isZero()
    }

    @Test
    fun `other cards and the switched-off rule get nothing`() {
        assertThat(bonus(ours = 0, theirs = 9, card = "troll")).isZero()
        assertThat(bonus(ours = 0, theirs = 9, on = false)).isZero()
    }

    @Test
    fun `a good Doorstep goes before the reap that would spoil it`() {
        val s = scenario {
            player1 {
                house(House.SANCTUM)
                hand("doorstep-to-heaven")
                inPlay("sequis")
                amber(5)
            }
            player2 { amber(9) }
        }
        s.p1.amber = 5
        s.p2.amber = 9
        s.p1.activeHouse = House.SANCTUM
        val ai = TacticalAI(library, AISettings().withOverrides("doorstepEager=true"))
        val actions = com.aember.analyzer.domain.engine.action.ActionGenerator(library).generate(s.game)
        assertThat(ai.choose(s.game, actions)).isInstanceOf(PlayCardAction::class.java)
    }
}
