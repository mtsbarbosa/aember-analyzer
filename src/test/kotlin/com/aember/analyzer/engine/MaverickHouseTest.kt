package com.aember.analyzer.engine

import com.aember.analyzer.domain.engine.SeededIdGenerator
import com.aember.analyzer.domain.engine.action.ActionExecutor
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.DiscardAction
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.action.ReapUse
import com.aember.analyzer.domain.engine.action.UseCreatureAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.model.DeckCard
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** A maverick (or anomaly) card belongs to the house its deck lists it under, not the one printed on the card. */
class MaverickHouseTest {
    private val library = CoreCardLibrary.create()
    private val generator = ActionGenerator(library)
    private val executor = ActionExecutor(library, SeededIdGenerator(1))

    /** Urchin is printed Shadows; this deck holds it as a Dis maverick. */
    private fun game(house: House): GameState {
        val deck = EngineTestHelper.emptyDeck().copy(
            cards = listOf(DeckCard("urchin", 1, House.DIS, true, false, emptyList(), false, null))
        )
        val g = EngineTestHelper.makeGame(player0Deck = deck)
        g.activePlayer().hand.add("urchin")
        g.activePlayer().activeHouse = house
        return g
    }

    @Test
    fun `is played and discarded on its maverick house only`() {
        val dis = generator.generate(game(House.DIS))
        assertThat(dis.filterIsInstance<PlayCardAction>()).isNotEmpty()
        assertThat(dis.filterIsInstance<DiscardAction>()).isNotEmpty()

        val shadows = generator.generate(game(House.SHADOWS))
        assertThat(shadows.filterIsInstance<PlayCardAction>()).isEmpty()
        assertThat(shadows.filterIsInstance<DiscardAction>()).isEmpty()
    }

    @Test
    fun `enters play as its maverick house and is used with it`() {
        val g = game(House.DIS)
        executor.execute(g, generator.generate(g).filterIsInstance<PlayCardAction>().first())
        val urchin = g.activePlayer().creatures.single()
        assertThat(urchin.house).isEqualTo(House.DIS)
        assertThat(g.activePlayer().cardsPlayedThisTurnByHouse[House.DIS]).isEqualTo(1)
        urchin.exhausted = false
        assertThat(generator.generate(g).filterIsInstance<UseCreatureAction>()).anyMatch { it.useType is ReapUse }
    }

    @Test
    fun `counts as its maverick house when discarded`() {
        val g = game(House.DIS)
        executor.execute(g, DiscardAction("urchin"))
        assertThat(g.activePlayer().discardedHousesThisTurn).containsExactly(House.DIS)
    }
}
