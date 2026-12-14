package com.aember.analyzer.domain.ai.tactical.choices

import com.aember.analyzer.domain.engine.lowercaseCardText
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.valuation.AriseValuation
import com.aember.analyzer.domain.ai.tactical.valuation.CardPlayValuation
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.House

/** Which card to take, return, copy, archive or tuck away. */
class CardChoices(
    private val context: AiContext,
    private val arise: AriseValuation,
    private val cardValue: CardPlayValuation
) {
    private val library = context.library
    private val picks = context.settings.picks

    /** Taking the archives is all or nothing: worth it when some card of ours there is wanted. */
    fun archivePickup(game: GameState): Boolean {
        val player = game.activePlayer()
        val abducted = player.abductedCardIds.toMutableList()
        // Abducted creatures alone stay (taking them hands them back).
        return player.archives.filterNot { abducted.remove(it) }.any { !keptInArchives(it, game, player) }
    }

    /**
     * Key cheats stay archived (safe from discards and fodder cycling) until the amber on hand is within the hold
     * window of what they need; a dead Arise! waits until the discard pile has something worth returning.
     */
    private fun keptInArchives(id: String, game: GameState, player: PlayerState): Boolean {
        if (picks.archiveDeadArise && context.traits.isAriseCard(id)) {
            return arise.richestDiscard(player) < picks.ariseMinValue
        }
        val need = context.keyCheats.keyCheatNeed(id, game, player) ?: return false
        return player.amber < need - context.settings.keys.keyCheatHoldWindow
    }

    /** Arise!: the house whose discarded creatures are worth replaying most. */
    fun returnHouse(player: PlayerState, candidates: Map<House, List<String>>): House? {
        if (!picks.ariseSmartHouse) return null
        return candidates.maxByOrNull { (house, ids) -> arise.houseWorth(player, house, ids) }?.key
    }

    fun copyTarget(game: GameState, player: PlayerState, options: List<String>): String? =
        if (!picks.discardPickSmart) null else options.maxByOrNull { cardValue.value(it, game, player, true) }

    fun discardReturn(game: GameState, player: PlayerState, options: List<String>): String? =
        if (!picks.discardPickSmart) null else options.maxByOrNull { cardValue.value(it, game, player, false) }

    /**
     * What an archive-from-hand effect hides: key cheats, then "steal all but N" / Doorstep style controllers,
     * then an Arise! with nothing to return yet.
     */
    fun archiveCard(game: GameState, player: PlayerState, hand: List<String>): String? {
        if (!picks.archiveDeadArise) return null
        hand.firstOrNull { it in ARCHIVED_KEY_CHEATS || (context.settings.keys.aoaKeyCheats && it == "nightforge") }
            ?.let { return it }
        hand.firstOrNull(::isAmberController)?.let { return it }
        return hand.firstOrNull {
            context.traits.isAriseCard(it) && arise.worth(game, player).first < picks.ariseMinValue
        }
    }

    /**
     * Masterplan tucks a key cheat (human logs, Torsen vs Ingrid: 3 of 5 Key Charge forges came from beneath
     * Masterplan): it waits there without a hand slot and its Omni plays it in any house.
     */
    fun beneathCard(game: GameState, hand: List<String>): String? {
        if (!context.settings.keys.masterplanKeyCheat) return null
        val player = game.activePlayer()
        return hand.firstOrNull { context.keyCheats.keyCheatNeed(it, game, player) != null }
    }

    private fun isAmberController(id: String): Boolean {
        val text = library.cardData(id)?.text.orEmpty().lowercaseCardText()
        return text.contains("steal all but") || text.contains("reduced to 5") || id == "doorstep-to-heaven"
    }

    private companion object {
        val ARCHIVED_KEY_CHEATS = setOf("key-charge", "chota-hazri", "key-of-darkness")
    }
}
