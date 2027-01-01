package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.AiKnowledge
import com.aember.analyzer.domain.ai.KeyCheat
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House

/** Cards that forge outside the forge phase: what they need, and the decks that hold them. */
class KeyCheatValuation(
    private val library: CardLibrary,
    private val settings: AISettings,
    private val knowledge: AiKnowledge = AiKnowledge.bundled
) {

    private val burstCache = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /**
     * Amber the player needs on hand to play a key-cheat card for its forge, or null when
     * [cardId] is not a (simple) key cheat. Key Charge / Chota Hazri lose 1A first, so they
     * need the key cost plus one; Key of Darkness forges at +6 (+2 if the opponent has no amber).
     */
    fun keyCheatNeed(cardId: String, game: GameState, player: PlayerState): Int? {
        val cost = ForgeRules.keyCost(library, game, player) + player.keyCostNextTurnBonus + ForgeRules.nightmareCost(game)
        return when (KeyCheat.of(cardId, settings.keys.aoaKeyCheats, settings.keys.wcKeyCheats)) {
            KeyCheat.KEY_CHARGE, KeyCheat.CHOTA_HAZRI -> cost + 1
            KeyCheat.KEY_OF_DARKNESS -> cost + if (game.opponent(player).amber == 0) 2 else 6
            // +9 cost reduced by 1 per card left in hand; its own amber icon pays 1 before the forge.
            KeyCheat.KEY_ABDUCTION -> abductionNeed(game, player, player.hand.size)
            // Forges at +4A, only when no key was forged this turn (the play rule checks that).
            KeyCheat.NIGHTFORGE -> cost + 4
            // Forges at +10A, reduced by 1A per card in hand (the card itself is already played).
            KeyCheat.DATA_FORGE -> (cost + 10 - (player.hand.size - 1).coerceAtLeast(0)).coerceAtLeast(1)
            // Forges at +8A, reduced by 1A per A on friendly creatures.
            KeyCheat.IMPERIAL_FORGE -> (cost + 8 - player.creatures.sumOf { it.capturedAmber }).coerceAtLeast(1)
            // Forges at +7A, reduced by 1A (to a maximum of 6) per house among the cards in play.
            KeyCheat.FORGING_AN_ALLIANCE -> {
                val houses = (game.players.flatMap { it.cardsInPlay() }.map { it.house }.toSet()).size
                (cost + 7 - minOf(6, houses)).coerceAtLeast(1)
            }
            // No amber sum: Epic Quest counts Sanctum plays, Might Makes Right counts power (forgesBySacrifice).
            KeyCheat.EPIC_QUEST, KeyCheat.MIGHT_MAKES_RIGHT, null -> null
        }
    }

    /** Amber needed for a Key Abduction played from a hand of [handSize] cards, the Abduction among them. */
    fun abductionNeed(game: GameState, player: PlayerState, handSize: Int): Int {
        val cost = ForgeRules.keyCost(library, game, player) + player.keyCostNextTurnBonus + ForgeRules.nightmareCost(game)
        // our Mars creatures return to hand first, so they shrink the cost as well
        val returned = if (settings.keys.abductionCountsReturned)
            player.creatures.count { it.house == House.MARS } else 0
        // Its own amber icon can pay the whole cost, so nothing on hand is needed (Martian Generosity leaves 0).
        val floor = if (settings.keys.generosityCombo && holdsAbductionPair(player)) 0 else 1
        return (cost + 9 - (handSize - 1).coerceAtLeast(0) - returned - 1).coerceAtLeast(floor)
    }

    /** The deck holds both Key Abduction and Martian Generosity. */
    fun holdsAbductionPair(player: PlayerState): Boolean =
        player.deck.cards.any { it.cardId == AbductionCombo.ABDUCTION } &&
            player.deck.cards.any { it.cardId == AbductionCombo.GENEROSITY }

    /** Might Makes Right forges for free by sacrificing creatures with 25 or more total power. */
    fun forgesBySacrifice(cardId: String, player: PlayerState): Boolean =
        KeyCheat.of(cardId, settings.keys.aoaKeyCheats, settings.keys.wcKeyCheats) == KeyCheat.MIGHT_MAKES_RIGHT &&
            player.creatures.sumOf { it.power } >= 25

    /** Sum of burst-card weights x copies in the player's deck (see ai/burst-cards.txt). */
    fun burstScore(player: PlayerState): Int =
        burstCache.getOrPut(player.deck.uuid) {
            player.deck.cards.sumOf { (knowledge.burstWeights[it.cardId] ?: 0) * it.count }
        }

    /** True when this deck is a burst deck and the burst-hold rule is on: key cheats are kept from turn one. */
    fun holdsKeyCheatsAlways(player: PlayerState): Boolean =
        settings.keys.burstHold && burstScore(player) >= settings.keys.burstThreshold
}
