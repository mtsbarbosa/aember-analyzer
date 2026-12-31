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

/** Too Much to Protect / Fogbank / Shatter Storm are held until their condition fits. */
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
        TacticalAI(library, AISettings.DEFAULT.withOverrides("conditionalHold=true")).choose(g, ActionGenerator(library).generate(g))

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

    @Test
    fun `Shatter Storm is kept in hand while it would take little, with the default settings`() {
        val ai = TacticalAI(library, AISettings.DEFAULT)
        fun choice(own: Int, opp: Int): Action {
            val g = game("shatter-storm", House.MARS, ownAmber = own, oppAmber = opp)
            return ai.choose(g, ActionGenerator(library).generate(g))
        }
        // Neither played nor discarded: the turn ends with it in hand.
        assertThat(choice(own = 0, opp = 10)).isEqualTo(EndTurnAction)
        assertThat(choice(own = 2, opp = 2)).isEqualTo(EndTurnAction)
        assertThat(choice(own = 2, opp = 10)).isEqualTo(PlayCardAction("shatter-storm"))
    }

    private fun comboAi() =
        TacticalAI(library, AISettings.DEFAULT.withOverrides("conditionalHold=true,tmtpComboDeny=true,fogbankHold=false"))

    @Test
    fun `Too Much to Protect at 7 is held without a combo and played first with Nerve Blast in hand`() {
        val alone = game("too-much-to-protect", House.SHADOWS, oppAmber = 7)
        assertThat(comboAi().choose(alone, ActionGenerator(library).generate(alone))).isNotEqualTo(PlayCardAction("too-much-to-protect"))

        // 7 -> 6 by Too Much to Protect, Nerve Blast steals 1 more -> 5: the opponent cannot forge at cost 6.
        val combo = game("too-much-to-protect", House.SHADOWS, oppAmber = 7)
        combo.activePlayer().hand.add("nerve-blast")
        assertThat(comboAi().choose(combo, ActionGenerator(library).generate(combo))).isEqualTo(PlayCardAction("too-much-to-protect"))
    }

    @Test
    fun `combo cards of another house do not count`() {
        val g = game("too-much-to-protect", House.SHADOWS, oppAmber = 7)
        g.activePlayer().hand.add("charette")
        assertThat(comboAi().choose(g, ActionGenerator(library).generate(g))).isNotEqualTo(PlayCardAction("too-much-to-protect"))
    }

    private fun houseGame(oppAmber: Int): GameState {
        val deck = Deck(
            uuid = "deck", name = "deck", expansion = 341, identity = "deck",
            houses = listOf(House.SHADOWS, House.DIS, House.BROBNAR),
            cards = listOf(
                DeckCard("too-much-to-protect", 1, House.SHADOWS, false, false, emptyList(), false),
                DeckCard("guardian-demon", 1, House.DIS, false, false, emptyList(), false),
                DeckCard("dust-imp", 1, House.DIS, false, false, emptyList(), false)
            )
        )
        val g = EngineTestHelper.makeGame(player0Deck = deck, activePlayerIndex = 0)
        g.activePlayer().hand.addAll(listOf("too-much-to-protect", "guardian-demon", "dust-imp"))
        g.activePlayer().activeHouse = null
        g.activePlayer().amber = 2
        g.opponent().amber = oppAmber
        return g
    }

    private fun chosenHouse(g: GameState, settings: AISettings): House {
        val choice = TacticalAI(library, settings).choose(g, ActionGenerator(library).generate(g))
        return (choice as com.aember.analyzer.domain.engine.action.ChooseHouseAction).house
    }

    @Test
    fun `steal-aware house choice goes to the Too Much to Protect house against a big bank`() {
        val on = AISettings.DEFAULT
        assertThat(chosenHouse(houseGame(13), on)).isEqualTo(House.SHADOWS)
        // Against a small bank the card steals nothing: the bonus is absent and the Dis hand wins.
        assertThat(chosenHouse(houseGame(5), on)).isEqualTo(House.DIS)
    }

    @Test
    fun `steal cards written with the amber symbol count as denial when the opponent threatens a key`() {
        fun game(): GameState {
            val deck = Deck(
                uuid = "deck", name = "deck", expansion = 341, identity = "deck",
                houses = listOf(House.SHADOWS, House.DIS, House.BROBNAR),
                cards = listOf(
                    DeckCard("nerve-blast", 1, House.SHADOWS, false, false, emptyList(), false),
                    DeckCard("dust-imp", 1, House.DIS, false, false, emptyList(), false),
                    DeckCard("guardian-demon", 1, House.DIS, false, false, emptyList(), false)
                )
            )
            val g = EngineTestHelper.makeGame(player0Deck = deck, activePlayerIndex = 0)
            g.activePlayer().hand.addAll(listOf("nerve-blast", "dust-imp", "guardian-demon"))
            g.activePlayer().activeHouse = null
            g.activePlayer().amber = 2
            g.opponent().amber = 5
            return g
        }
        val off = chosenHouse(game(), AISettings.DEFAULT.withOverrides("houseDenialSymbol=false"))
        val on = chosenHouse(game(), AISettings.DEFAULT.withOverrides("houseDenialSymbol=true,houseDenialBonus=3.0"))
        assertThat(on).isEqualTo(House.SHADOWS)
        assertThat(off).isNotEqualTo(House.SHADOWS)
    }
}
