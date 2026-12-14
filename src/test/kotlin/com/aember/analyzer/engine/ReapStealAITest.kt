package com.aember.analyzer.engine

import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.DeckCard
import com.aember.analyzer.domain.model.House
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Dimension Door goes before the reaps once the opponent's bank covers them. */
class ReapStealAITest {
    private val library = com.aember.analyzer.engine.support.CoreCardLibrary.create()

    private fun game(reapers: Int, oppAmber: Int): GameState {
        val deck = Deck(
            uuid = "deck", name = "deck", expansion = 341, identity = "deck",
            houses = listOf(House.LOGOS, House.DIS, House.BROBNAR),
            cards = listOf(DeckCard("dimension-door", 1, House.LOGOS, false, false, emptyList(), false))
        )
        val g = EngineTestHelper.makeGame(player0Deck = deck, activePlayerIndex = 0)
        g.activePlayer().hand.add("dimension-door")
        g.activePlayer().activeHouse = House.LOGOS
        g.opponent().amber = oppAmber
        repeat(reapers) {
            val c = EngineTestHelper.creature("own-$it", it, owner = 0, power = 3)
            c.house = House.LOGOS
            c.exhausted = false
            g.activePlayer().creatures.add(c)
        }
        return g
    }

    private fun best(g: GameState) = TacticalAI(library).choose(g, ActionGenerator(library).generate(g))

    @Test
    fun `played before reaping when the opponent can pay every reap`() {
        assertThat(best(game(reapers = 2, oppAmber = 4))).isEqualTo(PlayCardAction("dimension-door"))
    }

    @Test
    fun `reaps first while the opponent cannot pay every reap`() {
        assertThat(best(game(reapers = 3, oppAmber = 1))).isInstanceOf(UseCreatureAction::class.java)
    }

    @Test
    fun `not played with nothing to reap with`() {
        assertThat(best(game(reapers = 0, oppAmber = 4))).isNotEqualTo(PlayCardAction("dimension-door"))
    }
}
