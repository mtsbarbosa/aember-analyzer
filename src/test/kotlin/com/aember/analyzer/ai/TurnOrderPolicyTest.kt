package com.aember.analyzer.ai

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.ai.valuation.library
import com.aember.analyzer.domain.ai.tactical.ScoredAction
import com.aember.analyzer.domain.ai.tactical.TurnOrderPolicy
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.DiscardAction
import com.aember.analyzer.domain.engine.action.EndTurnAction
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class TurnOrderPolicyTest {

    private val context = context()
    private val policy = TurnOrderPolicy(context)
    private val settings = context.settings

    private fun pick(vararg scored: Pair<Action, Double>) =
        policy.pickBest(scored.map { ScoredAction(it.first, it.second, "") }).action

    private val omega = PlayCardAction("little-niff")

    @Test
    fun `an Omega play waits for everything else worth doing`() {
        assertThat(pick(omega to 5.0, PlayCardAction("troll") to 1.0)).isEqualTo(PlayCardAction("troll"))
    }

    @Test
    fun `it is played when only ending, discarding itself or worthless actions are left`() {
        assertThat(
            pick(omega to 5.0, EndTurnAction to 1.0, DiscardAction("little-niff") to 2.0, PlayCardAction("troll") to -1.0)
        ).isEqualTo(omega)
    }

    private val alpha = CoreCardLibrary.cards.first {
        "alpha" in it.keywords && "omega" !in it.keywords && it.id != "binate-rupture"
    }.id

    @Test
    fun `an Alpha card worth playing goes first`() {
        val s = board(me = {})

        assertThat(policy.alphaAdjust(s.game, alpha, 1.0, wasted = false))
            .isEqualTo(1.0 + settings.cards.alphaFirstBonus)
        assertThat(policy.alphaAdjust(s.game, alpha, 1.0, wasted = true)).isEqualTo(1.0)
        assertThat(policy.alphaAdjust(s.game, "troll", 1.0, wasted = false)).isEqualTo(1.0)

        s.game.actionsThisPhase = 1
        assertThat(policy.alphaAdjust(s.game, alpha, 1.0, wasted = false)).isEqualTo(1.0)
    }

    @Test
    fun `Binate Rupture is played only while doubling favours us`() {
        fun score(mine: Int, theirs: Int): Double {
            val s = board(House.LOGOS, me = {})
            s.p1.amber = mine
            s.p2.amber = theirs
            return policy.alphaAdjust(s.game, "binate-rupture", 1.0, wasted = false)
        }

        assertThat(score(mine = 5, theirs = 2)).isEqualTo(1.0 + settings.cards.alphaFirstBonus)
        assertThat(score(mine = 1, theirs = 5)).isEqualTo(-1.0)
        // Doubling three would hand them a key.
        assertThat(score(mine = 5, theirs = 3)).isEqualTo(-1.0)
    }

    @Test
    fun `a card both Alpha and Omega replaces the turn only when its steal is worth it`() {
        val swindle = CoreCardLibrary.cards.first { "alpha" in it.keywords && "omega" in it.keywords }
        assertThat(library.cardData(swindle.id)).isNotNull()
        fun score(opponentAmber: Int): Double {
            val s = board(swindle.house, me = {})
            s.p2.amber = opponentAmber
            return policy.alphaAdjust(s.game, swindle.id, 1.0, wasted = false)
        }

        assertThat(score(0)).isEqualTo(-1.0)
        assertThat(score(9)).isEqualTo(1.0 + settings.cards.alphaFirstBonus)
    }
}
