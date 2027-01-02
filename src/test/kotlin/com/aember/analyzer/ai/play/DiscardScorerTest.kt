package com.aember.analyzer.ai.play

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.ai.valuation.library
import com.aember.analyzer.domain.ai.tactical.play.DiscardScorer
import com.aember.analyzer.domain.ai.tactical.valuation.DamageComboPlanner
import com.aember.analyzer.domain.engine.action.DiscardAction
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test

class DiscardScorerTest {

    private val context = context()
    private val settings = context.settings
    private val scorer = DiscardScorer(context, DamageComboPlanner(context))

    private fun Scenario.weighDiscard(id: String) = scorer.score(game, DiscardAction(id))

    @Test
    fun `a card with no reason to keep it scores the discard weight`() {
        val scored = board(House.BROBNAR, me = { hand("troll") }).weighDiscard("troll")

        assertThat(scored.score).isEqualTo(settings.core.discardWeight)
        assertThat(scored.rationale).isEqualTo("discard")
    }

    @Test
    fun `a key cheat is kept while the amber is close`() {
        val s = board(House.UNTAMED, me = { hand("key-charge") })
        s.p1.amber = 5
        val close = s.weighDiscard("key-charge")

        assertThat(close.score)
            .isCloseTo(settings.core.discardWeight - settings.keys.keyCheatKeepValue, within(1e-9))
        assertThat(close.rationale).contains("holds key cheat")

        s.p1.amber = 0
        assertThat(s.weighDiscard("key-charge").score).isEqualTo(settings.core.discardWeight)
    }

    @Test
    fun `Mimicry is kept`() {
        val s = board(House.UNTAMED, me = { hand("mimicry") })

        assertThat(s.weighDiscard("mimicry").score)
            .isCloseTo(settings.core.discardWeight - settings.picks.mimicryKeep, within(1e-9))
    }

    @Test
    fun `a ready-count card waits for the creatures already out`() {
        val house = library.cardData("psychic-network")!!.house
        val creature = CoreCardLibrary.cards.first { it.house == house && it.type == CardType.CREATURE }.id
        val out = board(house, me = { inPlay(creature); hand("psychic-network") })
        val none = board(house, me = { hand("psychic-network") })

        assertThat(out.weighDiscard("psychic-network").score)
            .isCloseTo(settings.core.discardWeight - settings.cards.readyCountKeep, within(1e-9))
        assertThat(none.weighDiscard("psychic-network").score).isEqualTo(settings.core.discardWeight)
    }
}
