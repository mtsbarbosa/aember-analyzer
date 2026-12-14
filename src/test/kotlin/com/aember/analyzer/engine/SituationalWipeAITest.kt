package com.aember.analyzer.engine

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.DiscardAction
import com.aember.analyzer.domain.engine.action.EndTurnAction
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.DeckCard
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.model.Rarity
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * Phase 6a (waste-avoidance increment): situational (wipe) card valuation.
 * Tests construct boards and assert the tactical AI's hold/keep decisions
 * for wipe-tagged cards.
 */
class SituationalWipeAITest {

    // keep-value is opt-in (ablation showed no ladder effect); tests exercise it explicitly
    private val settingsOn = AISettings.DEFAULT.withOverrides("situationalValuation=true,wipeKeepValue=1.2")
    private val settingsOff = AISettings.DEFAULT.withOverrides("situationalValuation=false")

    private val library = CardLibrary(
        mapOf(
            "gateway-to-dis" to catalogCard("gateway-to-dis", House.DIS, CardType.ACTION),
            "dis-bruiser" to catalogCard("dis-bruiser", House.DIS, CardType.CREATURE, power = 5),
            "brobnar-fodder" to catalogCard("brobnar-fodder", House.BROBNAR, CardType.ACTION)
        )
    )

    private fun catalogCard(
        cardId: String,
        house: House,
        type: CardType,
        power: Int? = null
    ): CatalogCard = CatalogCard(
        id = cardId,
        name = cardId,
        number = "000",
        image = "",
        expansion = 341,
        house = house,
        type = type,
        rarity = Rarity.COMMON,
        amber = 0,
        armor = null,
        power = power,
        text = "",
        keywords = emptyList(),
        traits = emptyList()
    )

    private fun deckCard(cardId: String, house: House): DeckCard = DeckCard(
        cardId = cardId,
        count = 1,
        effectiveHouse = house,
        maverick = false,
        anomaly = false,
        enhancements = emptyList(),
        isNonDeck = false
    )

    private fun wipeGame(
        own: List<InPlayCard> = emptyList(),
        enemy: List<InPlayCard> = emptyList(),
        hand: List<String>,
        extraDeckIds: List<Pair<String, House>> = emptyList()
    ): GameState {
        val deckIds = hand.map { id ->
            val card = library.cardData(id)!!
            id to card.house
        } + extraDeckIds
        val deck = Deck(
            uuid = "deck",
            name = "deck",
            expansion = 341,
            identity = "deck",
            houses = listOf(House.DIS, House.BROBNAR, House.UNTAMED),
            cards = deckIds.map { (id, house) -> deckCard(id, house) }
        )
        val game = EngineTestHelper.makeGame(
            player0Creatures = own,
            player1Creatures = enemy,
            player0Deck = deck,
            activePlayerIndex = 0
        )
        game.activePlayer().hand.addAll(hand)
        game.activePlayer().activeHouse = House.DIS
        return game
    }

    private fun bestAction(game: GameState, settings: AISettings): Action {
        val ai = TacticalAI(library, settings)
        val actions = ActionGenerator(library).generate(game)
        return ai.choose(game, actions)
    }

    private fun enemyCreature(power: Int, index: Int): InPlayCard =
        EngineTestHelper.creature("enemy-$index", index, owner = 1, power = power)

    private fun ownCreature(power: Int, index: Int): InPlayCard =
        EngineTestHelper.creature("own-$index", index, owner = 0, power = power)

    @Test
    fun `wipe into an empty enemy board while we are ahead is not played`() {
        val game = wipeGame(
            own = listOf(ownCreature(5, 0), ownCreature(5, 1)),
            hand = listOf("gateway-to-dis")
        )
        assertThat(bestAction(game, settingsOn)).isEqualTo(DiscardAction("gateway-to-dis"))
    }

    @Test
    fun `wipe into an enemy-dominant board is played`() {
        val game = wipeGame(
            enemy = listOf(enemyCreature(8, 0), enemyCreature(8, 1), enemyCreature(8, 2)),
            hand = listOf("gateway-to-dis")
        )
        assertThat(bestAction(game, settingsOn)).isEqualTo(PlayCardAction("gateway-to-dis", placementIndex = 0))
    }

    @Test
    fun `full wipe into an even board does not pay for its chains`() {
        val game = wipeGame(
            own = listOf(ownCreature(5, 0)),
            enemy = listOf(enemyCreature(5, 0)),
            hand = listOf("gateway-to-dis")
        )
        assertThat(bestAction(game, settingsOn)).isEqualTo(DiscardAction("gateway-to-dis"))
    }

    @Test
    fun `without the flag the wipe is played into an own-ahead board (old behavior)`() {
        val game = wipeGame(
            own = listOf(ownCreature(5, 0), ownCreature(5, 1)),
            hand = listOf("gateway-to-dis")
        )
        assertThat(bestAction(game, settingsOff)).isEqualTo(PlayCardAction("gateway-to-dis", placementIndex = 0))
    }

    @Test
    fun `wipe is kept over fodder while other cards of its house are in hand`() {
        val game = wipeGame(
            hand = listOf("gateway-to-dis", "dis-bruiser"),
            extraDeckIds = listOf("brobnar-fodder" to House.BROBNAR)
        )
        game.activePlayer().hand.add("brobnar-fodder")
        val ai = TacticalAI(library, settingsOn)
        val actions: List<Action> = listOf(
            DiscardAction("gateway-to-dis"),
            DiscardAction("brobnar-fodder")
        )
        assertThat(ai.choose(game, actions)).isEqualTo(DiscardAction("brobnar-fodder"))
    }

    @Test
    fun `wipe is discarded when its house has no other cards in hand`() {
        val game = wipeGame(hand = listOf("gateway-to-dis"))
        val ai = TacticalAI(library, settingsOn)
        val actions: List<Action> = listOf(
            DiscardAction("gateway-to-dis"),
            EndTurnAction
        )
        assertThat(ai.choose(game, actions)).isEqualTo(DiscardAction("gateway-to-dis"))
    }

    @Test
    fun `favorable wipe is played before a filler creature`() {
        val game = wipeGame(
            enemy = listOf(enemyCreature(8, 0), enemyCreature(8, 1), enemyCreature(8, 2)),
            hand = listOf("gateway-to-dis", "dis-bruiser")
        )
        assertThat(bestAction(game, settingsOn)).isEqualTo(PlayCardAction("gateway-to-dis", placementIndex = 0))
    }
}
