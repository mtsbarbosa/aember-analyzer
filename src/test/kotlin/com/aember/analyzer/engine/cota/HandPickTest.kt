package com.aember.analyzer.engine.cota

import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class HandPickTest {

    private val library = CoreCardLibrary.create()
    private val ai = TacticalAI(library)

    private fun board(amber: Int = 0, vararg hand: String): Scenario = scenario {
        player1 {
            house(House.LOGOS, House.SHADOWS, House.BROBNAR)
            amber(amber)
            hand(*hand)
        }
        player2 {}
    }.also { it.chooseHouse(House.LOGOS) }

    private fun Scenario.take(vararg top: String) = ai.chooseTopCard(game, p1, top.toList())
    private fun Scenario.archive() = ai.chooseArchiveCard(game, p1, p1.hand.toList())
    private fun Scenario.discard() = ai.chooseHandDiscard(game, p1, p1.hand.toList())

    @Test
    fun `taken to hand - scaling control first, then a card to play now, then the strongest house`() {
        val board = board(0, "troll", "bumpsy", "urchin")
        assertThat(board.take("too-much-to-protect", "mother", "headhunter")).isEqualTo("too-much-to-protect")
        assertThat(board.take("headhunter", "mother", "urchin")).isEqualTo("mother")
        assertThat(board.take("urchin", "headhunter")).isEqualTo("headhunter")
    }

    @Test
    fun `great control comes after scaling control and before a card to play now`() {
        val board = board(0, "troll")
        assertThat(board.take("charette", "too-much-to-protect", "mother")).isEqualTo("too-much-to-protect")
        assertThat(board.take("charette", "mother", "urchin")).isEqualTo("charette")
    }

    @Test
    fun `a key cheat is high value only with the amber for it`() {
        assertThat(board(5).take("key-charge", "mother")).isEqualTo("key-charge")
        assertThat(board(0).take("key-charge", "mother")).isEqualTo("mother")
    }

    @Test
    fun `archived - scaling control, else the best card of the other house held most`() {
        assertThat(board(0, "mother", "too-much-to-protect", "troll", "bumpsy").archive())
            .isEqualTo("too-much-to-protect")
        assertThat(board(0, "mother", "urchin", "troll", "bumpsy").archive()).isIn("troll", "bumpsy")
    }

    @Test
    fun `discarded - a lone card of another house, never a high-value one`() {
        assertThat(board(0, "mother", "urchin", "troll", "bumpsy").discard()).isEqualTo("urchin")
        assertThat(board(0, "mother", "too-much-to-protect", "troll", "bumpsy").discard()).isIn("troll", "bumpsy")
    }

    @Test
    fun `Eyegor and Sloppy Labwork use the ranking`() {
        val scenario = scenario {
            player1 {
                house(House.LOGOS, House.SHADOWS, House.BROBNAR)
                hand("eyegor", "sloppy-labwork", "too-much-to-protect", "urchin", "troll", "bumpsy")
                deck("headhunter", "doorstep-to-heaven", "mother")
            }
            player2 {}
        }
        scenario.game.topCardChooser = { p, top -> ai.chooseTopCard(scenario.game, p, top) }
        scenario.game.handDiscardChooser = { p, hand -> ai.chooseHandDiscard(scenario.game, p, hand) }
        scenario.game.archiveCardChooser = { p, hand -> ai.chooseArchiveCard(scenario.game, p, hand) }
        scenario.chooseHouse(House.LOGOS)
        scenario.play("eyegor")
        assertThat(scenario.p1.hand).contains("doorstep-to-heaven")
        assertThat(scenario.p1.discard).containsExactlyInAnyOrder("headhunter", "mother")
        scenario.play("sloppy-labwork")
        assertThat(scenario.p1.archives).containsAnyOf("too-much-to-protect", "doorstep-to-heaven")
        assertThat(scenario.p1.discard).contains("urchin")
    }
}
