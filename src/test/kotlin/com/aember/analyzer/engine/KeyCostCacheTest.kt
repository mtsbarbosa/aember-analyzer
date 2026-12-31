package com.aember.analyzer.engine

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.TurnPhases
import com.aember.analyzer.domain.engine.action.ActionExecutor
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Zone
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.EngineTestHelper.IncrementingIdGenerator
import com.aember.analyzer.engine.EngineTestHelper.creature
import com.aember.analyzer.engine.EngineTestHelper.emptyDeck
import com.aember.analyzer.engine.EngineTestHelper.makeGame
import com.aember.analyzer.engine.support.CoreCardLibrary
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/**
 * The key-cost modifier is cached on the player (batch 151) so the AI's many per-decision reads and
 * the forge check do not each walk every card in play. The cache must never outlive the engine
 * settling the state: `EffectRegistry.recalculate` (the fixpoint after every action) and
 * `TurnPhases.endMainPhase` (per-turn resets, the We Can All Win discount) clear it.
 */
class KeyCostCacheTest {

    private val library = CoreCardLibrary.create()
    private val idGenerator = IncrementingIdGenerator()

    private fun executor() = ActionExecutor(library, idGenerator)

    private fun game(): GameState = makeGame(
        player0Deck = emptyDeck(),
        player1Deck = emptyDeck()
    )

    private fun creature(
        cardId: String,
        owner: Int,
        power: Int,
        house: House = House.BROBNAR,
        index: Int = 0
    ): InPlayCard = InPlayCard(
        instanceId = "$cardId-$owner-$index",
        cardId = cardId,
        ownerIndex = owner,
        controllerIndex = owner,
        zone = Zone.PLAY_AREA,
        house = house,
        type = CardType.CREATURE,
        exhausted = false,
        power = power
    )

    @Test
    fun `the first read computes the modifier and the next one reuses it`() {
        val game = game()
        val player = game.activePlayer()
        val opponent = game.opponent()
        val enemy = creature("test-enemy", 1, power = 3)
        opponent.creatures.add(enemy)
        // The pack is on the opponent's creature, so from the host's perspective the player pays +2.
        playUpgrade(game, "jammer-pack", enemy.instanceId)

        assertThat(ForgeRules.keyCost(library, game, player)).isEqualTo(8)
        assertThat(player.keyCostModifierCache).isEqualTo(2)

        // A second read with a different board must not reuse a stale value.
        opponent.creatures.clear()
        EffectRegistry.recalculate(library, game)
        assertThat(ForgeRules.keyCost(library, game, player)).isEqualTo(6)
    }

    @Test
    fun `recalculate clears the cache of both players`() {
        val game = game()
        val p0 = game.players[0]
        val p1 = game.players[1]

        assertThat(ForgeRules.keyCost(library, game, p0)).isEqualTo(6)
        assertThat(ForgeRules.keyCost(library, game, p1)).isEqualTo(6)
        assertThat(p0.keyCostModifierCache).isNotNull()
        assertThat(p1.keyCostModifierCache).isNotNull()

        EffectRegistry.recalculate(library, game)
        assertThat(p0.keyCostModifierCache).isNull()
        assertThat(p1.keyCostModifierCache).isNull()
    }

    @Test
    fun `endMainPhase clears the cache so a reset key discount is honoured`() {
        val game = game()
        val player = game.activePlayer()
        // We Can All Win's discount, set outside an action for the sake of the test.
        game.keyDiscount = 1
        game.keyDiscountOwner = player.index
        game.keyDiscountOwnerTurnStarted = true
        assertThat(ForgeRules.keyCost(library, game, player)).isEqualTo(5)
        assertThat(ForgeRules.keyCost(library, game, game.opponent())).isEqualTo(5)

        TurnPhases.endMainPhase(game)

        assertThat(game.keyDiscount).isEqualTo(0)
        assertThat(ForgeRules.keyCost(library, game, player)).isEqualTo(6)
        assertThat(ForgeRules.keyCost(library, game, game.opponent())).isEqualTo(6)
    }

    @Test
    fun `the cache is per player`() {
        val game = game()
        val player = game.activePlayer()
        val opponent = game.opponent()
        val enemy = creature("test-enemy", 1, power = 3)
        opponent.creatures.add(enemy)
        playUpgrade(game, "jammer-pack", enemy.instanceId)

        assertThat(ForgeRules.keyCost(library, game, player)).isEqualTo(8)
        assertThat(player.keyCostModifierCache).isEqualTo(2)
        // The opponent pays their own side's modifiers, so their cache is independent.
        assertThat(ForgeRules.keyCost(library, game, opponent)).isEqualTo(6)
        assertThat(opponent.keyCostModifierCache).isEqualTo(0)
    }

    private fun playUpgrade(game: GameState, cardId: String, targetCreatureId: String) {
        val player = game.activePlayer()
        player.hand.add(cardId)
        executor().execute(game, com.aember.analyzer.domain.engine.action.PlayCardAction(cardId, targetCreatureId = targetCreatureId))
    }
}
