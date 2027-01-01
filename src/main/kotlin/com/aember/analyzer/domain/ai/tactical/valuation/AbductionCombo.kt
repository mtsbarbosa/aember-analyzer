package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.model.holdsCard
import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState

/**
 * Martian Generosity into Key Abduction: every amber lost draws two cards and every card in hand takes one off the
 * forge, so a modest bank forges once, or twice with both Abductions in hand. Archived cards count once picked up.
 * [hand] is what would be in hand; the current hand unless the archives are being weighed.
 */
class AbductionCombo(private val keyCheats: KeyCheatValuation, private val settings: AISettings) {

    /** The combo rules are on and the deck is built on the pair. */
    fun active(player: PlayerState): Boolean = settings.keys.generosityCombo && keyCheats.holdsAbductionPair(player)

    /** A Key Abduction in [hand] forges with the amber on hand. */
    fun forgesNow(game: GameState, player: PlayerState, hand: List<String> = player.hand): Boolean =
        hand.holdsCard(ABDUCTION) && player.amber >= keyCheats.abductionNeed(game, player, hand.size)

    /** Martian Generosity played now draws enough for a Key Abduction in [hand] to forge. */
    fun generosityForges(game: GameState, player: PlayerState, hand: List<String> = player.hand): Boolean {
        if (!hand.holdsCard(ABDUCTION) || !hand.holdsCard(GENEROSITY)) return false
        // Two per amber, its own bonus amber included, as far as deck and discard pile reach.
        val draws = minOf(2 * (player.amber + 1), player.library.size + player.discard.size)
        return keyCheats.abductionNeed(game, player, hand.size - 1 + draws) <= 0
    }

    /** A forge by Key Abduction is there to be had this turn. */
    fun ready(game: GameState, player: PlayerState, hand: List<String> = player.hand): Boolean =
        forgesNow(game, player, hand) || generosityForges(game, player, hand)

    companion object {
        const val ABDUCTION = "key-abduction"
        const val GENEROSITY = "martian-generosity"
    }
}
