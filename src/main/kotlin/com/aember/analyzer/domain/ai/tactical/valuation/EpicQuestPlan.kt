package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.model.holdsCard
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.tactical.CardTraits
import com.aember.analyzer.domain.ai.tactical.effectiveHouseOf
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.dsl.CardsOfHousePlayedThisTurn
import com.aember.analyzer.domain.engine.dsl.Conditional
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.House

/**
 * The Epic Quest plan (human Griffin logs: both games ended with the third key from Epic Quest). The artifact
 * is played early (it enters exhausted), Sanctum cards, our own Knights included, are archived, and on the big
 * turn the whole archive is picked up and 7 Sanctum cards are played before the Omni forges for 0.
 * The plan needs archive power in the deck ([AISettings.keys] `epicQuestMinArchivers`) besides Epic Quest itself.
 */
class EpicQuestPlan(
    private val library: CardLibrary,
    private val settings: AISettings
) {
    private val traits = CardTraits(library, settings)
    private val archivers = HashMap<String, Int>()

    /** The Omni's goal: [amount] cards of [house] played in one turn. Null when the card has none. */
    data class Goal(val house: House, val amount: Int)

    val goal: Goal? by lazy {
        (traits.omniEffect(CARD) as? Conditional)?.condition?.let { it as? CardsOfHousePlayedThisTurn }
            ?.let { Goal(it.house, it.amount) }
    }

    /** Epic Quest is ours to use (hand, in play or archived) and the deck can archive enough. */
    fun active(player: PlayerState): Boolean {
        if (!settings.keys.epicQuestPlan || goal == null) return false
        val owned = player.hand.holdsCard(CARD) || player.archives.holdsCard(CARD) || player.artifacts.any { it.cardId == CARD }
        return owned && archivePower(player) >= settings.keys.epicQuestMinArchivers
    }

    /** The artifact is in play and ready: its Omni can fire this turn. */
    fun usable(player: PlayerState): Boolean = player.artifacts.any { it.cardId == CARD && !it.exhausted }

    /** Goal-house cards waiting in hand and in the archives. */
    fun stock(player: PlayerState): Int {
        val house = goal?.house ?: return 0
        return (player.hand + player.archives).count { player.effectiveHouseOf(it) == house }
    }

    /**
     * Goal-house cards the plan can count on: in hand, archived, or Knights on the board that Epic Quest itself
     * archives. Epic Quest is not counted, it is played an earlier turn.
     */
    fun potential(player: PlayerState): Int {
        val house = goal?.house ?: return 0
        val cards = (player.hand + player.archives).count { CardKey.id(it) != CARD && player.effectiveHouseOf(it) == house }
        return cards + player.creatures.count { it.house == house }
    }

    /** Enough Sanctum is within reach to start the plan: Epic Quest goes down and the archiving begins. */
    fun startable(player: PlayerState): Boolean =
        active(player) && (usable(player) || player.artifacts.any { it.cardId == CARD } ||
            potential(player) >= settings.keys.epicQuestStartStock)

    /** Goal-house cards in hand now. */
    fun inHand(player: PlayerState): Int {
        val house = goal?.house ?: return 0
        return player.hand.count { player.effectiveHouseOf(it) == house }
    }

    fun playedThisTurn(player: PlayerState): Int = player.cardsPlayedThisTurnByHouse[goal?.house] ?: 0

    /** The count can be reached this turn from the hand alone. */
    fun reachableFromHand(player: PlayerState): Boolean =
        goal?.let { playedThisTurn(player) + inHand(player) >= it.amount } == true

    /** The count can be reached this turn once the archive is picked up (house phase, before the pick). */
    fun reachableWithArchive(player: PlayerState): Boolean =
        goal?.let { playedThisTurn(player) + stock(player) >= it.amount } == true

    /** Cards of the goal house the archive hides are still wanted for more than the count. */
    fun needsMoreStock(player: PlayerState): Boolean = goal?.let { stock(player) < it.amount + 1 } == true

    /**
     * The best wipe or stun waiting in the archive (Blinding Light against a big enemy board): its house and its net
     * worth now. Worth releasing the archive for when it clears [AISettings.keys] `epicQuestReleaseMin`.
     */
    fun archivedWipe(game: GameState, player: PlayerState, wipes: WipeValuation): Pair<House, Double>? {
        if (!settings.keys.epicQuestRelease) return null
        return player.archives.distinct().mapNotNull { id ->
            val tag = wipes.tagFor(id) ?: return@mapNotNull null
            val house = player.effectiveHouseOf(id) ?: return@mapNotNull null
            house to wipes.wipeDelta(game, tag, id) - wipes.wipeChainCost(id)
        }.maxByOrNull { it.second }?.takeIf { it.second >= settings.keys.epicQuestReleaseMin }
    }

    private fun archivePower(player: PlayerState): Int = archivers.getOrPut(player.deck.uuid) {
        player.deck.cards.filter { it.cardId != CARD }.sumOf { card ->
            if (library.cardData(card.cardId)?.tags?.contains(CardTag.ARCHIVE) == true) card.count else 0
        }
    }

    companion object {
        const val CARD = "epic-quest"
    }
}
