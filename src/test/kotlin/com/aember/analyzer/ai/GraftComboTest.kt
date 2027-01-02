package com.aember.analyzer.ai

import com.aember.analyzer.ai.valuation.board
import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.domain.ai.tactical.GraftCombo
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.Scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class GraftComboTest {

    private val graft = GraftCombo(context())

    private fun at(mine: Int, theirs: Int, house: House = House.LOGOS, hand: String = GraftCombo.GRAFT) =
        board(house, me = { hand(hand) }).also { it.p1.amber = mine; it.p2.amber = theirs }

    private fun Scenario.pays() = graft.binatePays(game, p1)

    @Test
    fun `the pair pays when they can already forge`() {
        assertThat(at(mine = 0, theirs = 6).pays()).isTrue()
    }

    @Test
    fun `giving them a key pays only when it gets us one`() {
        assertThat(at(mine = 3, theirs = 3).pays()).isTrue()
        assertThat(at(mine = 0, theirs = 3).pays()).isFalse()
        assertThat(at(mine = 5, theirs = 2).pays()).isFalse()
    }

    @Test
    fun `Graft has to be in hand and of the active house`() {
        assertThat(at(mine = 0, theirs = 6, hand = "troll").pays()).isFalse()
        assertThat(at(mine = 0, theirs = 6, house = House.DIS).pays()).isFalse()
    }

    @Test
    fun `the surplus is what their forge leaves`() {
        val s = at(mine = 0, theirs = 9)

        assertThat(graft.surplus(s.game, s.p1)).isEqualTo(3)
    }
}
