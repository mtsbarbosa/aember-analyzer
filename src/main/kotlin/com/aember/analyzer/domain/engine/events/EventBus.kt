package com.aember.analyzer.domain.engine.events

import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState

/**
 * Dispatches [GameEvent]s to reaction handlers. Stateless like
 * `EffectRegistry`: on every emit it walks all cards in play (creatures,
 * artifacts and upgrades) and invokes their `onEvent` hook. Cards that left
 * play no longer receive reactions; the card being destroyed does not react
 * to its own destruction because the event is emitted after removal.
 */
object EventBus {

    fun emit(library: CardLibrary, game: GameState, event: GameEvent) {
        traceBoard(library, game, event)
        game.players.forEach { player ->
            // keyteki "after a creature is destroyed" is a reaction: cards destroyed at the same time are gone by then.
            player.cardsInPlay()
                .filterNot { event is CreatureDestroyed && it.instanceId in game.dyingTogether }
                .forEach { dispatch(library, game, player, it, event) }
            player.creatures.toList().forEach { creature ->
                // A blank creature also loses the abilities its upgrades give it (Shadow of Dis).
                if (!creature.blanked) creature.upgrades.toList().forEach { dispatch(library, game, player, it, event) }
            }
        }
        // Turn-scoped subscriptions (e.g. Looter Goblin, Loot the Bodies) fire
        // after the in-play dispatch, independently of the reacting card's zone.
        game.turnScopedReactions.toList().forEach { subscription ->
            if (subscription.activeThroughTurn >= game.turn && subscription.check(event)) {
                val previous = game.currentEvent
                game.currentEvent = event
                try {
                    subscription.fire(game, game.player(subscription.ownerIndex))
                } finally {
                    game.currentEvent = previous
                }
            }
        }
        // Reactions may have changed anything a static-effect predicate or dynamic amount reads
        // (counters, damage, the board): the next key-cost read must not reuse a cached walk.
        game.players.forEach { it.keyCostModifierCache = null }
    }

    /**
     * Parseable board-presence trace in the match log (`tools/board-presence.py`): creatures entering and leaving play,
     * destructions and fight outcomes. Lines start with "board:" so the readable log parsers ignore them.
     */
    private fun traceBoard(library: CardLibrary, game: GameState, event: GameEvent) {
        fun tag(id: String) = id.take(8)
        when (event) {
            is CreatureEnteredPlay -> game.log("board: enter ${event.cardId} #${tag(event.instanceId)} P${event.playerIndex}")
            is CardLeftPlay -> if (library.cardData(event.cardId)?.type == com.aember.analyzer.domain.model.CardType.CREATURE)
                game.log("board: leave ${event.cardId} #${tag(event.instanceId)} P${event.controllerIndex}")
            is CreatureDestroyed -> game.log("board: destroyed ${event.cardId} #${tag(event.instanceId)} P${event.controllerIndex}")
            is FightResolved -> game.log("board: fight ${event.attackerCardId} P${event.attackerController} dies=${event.attackerDestroyed} " +
                "vs ${event.defenderCardId} P${event.defenderController} dies=${event.defenderDestroyed}")
            else -> Unit
        }
    }

    /** Delivers an event to a single card (also used for cards that already left play). */
    fun deliver(
        library: CardLibrary,
        game: GameState,
        player: PlayerState,
        card: InPlayCard,
        event: GameEvent
    ) = dispatch(library, game, player, card, event)

    private fun dispatch(
        library: CardLibrary,
        game: GameState,
        player: PlayerState,
        card: InPlayCard,
        event: GameEvent
    ) {
        val previous = game.currentEvent
        game.currentEvent = event
        try {
            library.scriptOf(card).onEvent(game, player, card, event)
        } finally {
            game.currentEvent = previous
        }
    }
}
