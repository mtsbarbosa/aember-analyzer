package com.aember.analyzer.engine

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.EndTurnAction
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.DeckCard
import com.aember.analyzer.domain.model.House
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Too Much to Protect / Lash of Broken Dreams / Fogbank are held until their condition fits. */
class ConditionalCardsAITest {
    private val library = com.aember.analyzer.engine.support.CoreCardLibrary.create()

    private fun game(card: String, house: House, ownAmber: Int = 3, oppAmber: Int): GameState {
        val deck = Deck(
            uuid = "deck", name = "deck", expansion = 341, identity = "deck",
            houses = listOf(house, House.DIS, House.BROBNAR),
            cards = listOf(DeckCard(card, 1, house, false, false, emptyList(), false))
        )
        val g = EngineTestHelper.makeGame(player0Deck = deck, activePlayerIndex = 0)
        g.activePlayer().hand.add(card)
        g.activePlayer().activeHouse = house
        g.activePlayer().amber = ownAmber
        g.opponent().amber = oppAmber
        return g
    }

    private fun best(g: GameState): Action =
        TacticalAI(library, AISettings.DEFAULT.copy(conditionalHold = true)).choose(g, ActionGenerator(library).generate(g))

    @Test
    fun `Too Much to Protect is held when it would steal little`() {
        assertThat(best(game("too-much-to-protect", House.SHADOWS, oppAmber = 7))).isEqualTo(EndTurnAction)
    }

    @Test
    fun `Too Much to Protect is played when it steals three or more`() {
        assertThat(best(game("too-much-to-protect", House.SHADOWS, oppAmber = 10)))
            .isEqualTo(PlayCardAction("too-much-to-protect"))
    }

    @Test
    fun `Fogbank is held against a single enemy creature and played against two creatures`() {
        val single = game("fogbank", House.UNTAMED, oppAmber = 0)
        single.opponent().creatures.add(EngineTestHelper.creature("enemy-0", 0, owner = 1, power = 3))
        assertThat(best(single)).isEqualTo(EndTurnAction)
        val busy = game("fogbank", House.UNTAMED, oppAmber = 0)
        busy.activePlayer().creatures.add(EngineTestHelper.creature("own-0", 0, owner = 0, power = 3))
        busy.opponent().creatures.add(EngineTestHelper.creature("enemy-0", 0, owner = 1, power = 3))
        busy.opponent().creatures.add(EngineTestHelper.creature("enemy-1", 1, owner = 1, power = 3))
        assertThat(best(busy)).isEqualTo(PlayCardAction("fogbank"))
    }
}
