package com.aember.analyzer.ai.choices

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.domain.ai.tactical.choices.HandPicks
import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Drumble is scaling amber control, Charette great control; Troll and Bumpsy are Brobnar, Urchin Shadows. */
class HandPicksTest {

    private val context = context()
    private val picks = HandPicks(context, CardPlayValuation(context, AriseValuation(context)))

    private fun at(house: House, vararg hand: String) = board(house, me = { hand(*hand) })

    private fun Scenario.tier(id: String) = picks.tier(id, game, p1)

    @Test
    fun `scaling control ranks above great control, and that above the rest`() {
        val s = at(House.DIS, "drumble", "charette", "troll")

        assertThat(listOf("drumble", "charette", "troll").map { s.tier(it) }).containsExactly(2, 1, 0)
    }

    @Test
    fun `a key cheat ranks top once the amber is close`() {
        val s = at(House.UNTAMED, "key-charge")
        assertThat(s.tier("key-charge")).isZero()

        s.p1.amber = 6
        assertThat(s.tier("key-charge")).isEqualTo(2)
    }

    @Test
    fun `a high value card is taken before one of the active house`() {
        val s = at(House.BROBNAR, "troll")

        assertThat(picks.take(s.game, s.p1, listOf("troll", "charette"))).isEqualTo("charette")
    }

    @Test
    fun `else a card to play now, else one for the house held most`() {
        val now = at(House.SHADOWS, "troll", "bumpsy")
        val later = at(House.LOGOS, "troll", "bumpsy")

        assertThat(picks.take(now.game, now.p1, listOf("troll", "urchin"))).isEqualTo("urchin")
        assertThat(picks.take(later.game, later.p1, listOf("urchin", "troll"))).isEqualTo("troll")
    }

    @Test
    fun `the archive keeps a high value card of another house for later`() {
        val s = at(House.DIS, "drumble", "old-bruno")

        assertThat(picks.archive(s.game, s.p1, s.p1.hand) { null }).isEqualTo("old-bruno")
    }

    @Test
    fun `with no high value card the fallback decides, then the largest other house`() {
        val s = at(House.DIS, "dust-imp", "urchin", "troll", "bumpsy")

        assertThat(picks.archive(s.game, s.p1, s.p1.hand) { "urchin" }).isEqualTo("urchin")
        assertThat(picks.archive(s.game, s.p1, s.p1.hand) { null }).isIn("troll", "bumpsy")
    }

    @Test
    fun `the discard is from the house held least, not the active one`() {
        val s = at(House.DIS, "drumble", "dust-imp", "troll", "bumpsy", "urchin")

        assertThat(picks.discard(s.game, s.p1, s.p1.hand)).isEqualTo("urchin")
    }

    @Test
    fun `nothing is picked from no cards`() {
        val s = at(House.DIS)

        assertThat(picks.take(s.game, s.p1, emptyList())).isNull()
        assertThat(picks.discard(s.game, s.p1, emptyList())).isNull()
    }
}
