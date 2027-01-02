package com.aember.analyzer.domain.ai.tactical.choices

import com.aember.analyzer.domain.model.holdsCard
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.KeyCheat
import com.aember.analyzer.domain.ai.tactical.valuation.AbductionCombo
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
    private val handPicks = HandPicks(context, cardValue)

    /** Taking the archives is all or nothing: worth it when some card of ours there is wanted. */
    fun archivePickup(game: GameState): Boolean {
        val player = game.activePlayer()
        epicQuestPickup(game, player)?.let { return it }
        abductionPickup(game, player)?.let { return it }
        if (picks.archiveTaxHold && holdsArchiveTax(player)) return false
        val abducted = player.abductedCardIds.toMutableList()
        // Abducted creatures alone stay (taking them hands them back).
        return player.archives.filterNot { abducted.remove(it) }.any { !keptInArchives(it, game, player) }
    }

    /**
     * With a Key Abduction in hand or archived, the archives are left to grow (archived cards do not stop draws)
     * until taking them on a Mars turn makes a forge. Null when the rule does not apply.
     */
    private fun abductionPickup(game: GameState, player: PlayerState): Boolean? {
        if (!context.settings.keys.comboArchiveHold || !context.abduction.active(player)) return null
        val abducted = player.abductedCardIds.toMutableList()
        val all = player.hand + player.archives.filterNot { abducted.remove(it) }
        if (!all.holdsCard(AbductionCombo.ABDUCTION)) return null
        return player.activeHouse == House.MARS && context.abduction.ready(game, player, all)
    }

    /** An archive-tax creature (Edai-Edie 4x4) is in play, the hand is full enough and the archive is not yet big: leave the cards where they tax. */
    private fun holdsArchiveTax(player: PlayerState): Boolean =
        player.creatures.any { context.library.cardData(it.cardId)?.tags?.contains(CardTag.ARCHIVE_TAX) == true } &&
            player.hand.size >= picks.archiveTaxHandMin && player.archives.size < picks.archiveTaxMax

    /**
     * Epic Quest plan: the archive waits until it is Sanctum's turn, the artifact is ready and the archive plus the
     * hand reach the count; it is not kept once the opponent is about to win. Null when the plan does not apply.
     */
    private fun epicQuestPickup(game: GameState, player: PlayerState): Boolean? {
        val quest = context.epicQuest
        if (!context.settings.keys.epicQuestStock || !quest.active(player)) return null
        if (player.archives.none {
            player.deck.cards.find { c -> c.cardId == CardKey.id(it) }
                             ?.effectiveHouse == quest.goal?.house })
            return null
        if (game.opponent(player).keys >= context.settings.keys.epicQuestOpponentKeys) return null
        context.epicQuest.archivedWipe(game, player, context.wipeValue)?.let { (house, _) ->
            if (player.activeHouse == house) return true
        }
        val ready = quest.usable(player) && player.activeHouse == quest.goal?.house && quest.reachableWithArchive(player)
        return ready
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

    /** A combo piece we lack comes first (human logs: Glimmer brings Martian Generosity back on an Untamed turn). */
    fun recover(player: PlayerState, options: List<String>): String? {
        if (!picks.recoverComboPiece || !context.abduction.active(player)) return null
        return missingComboPiece(player, options)
    }

    fun discardArchive(player: PlayerState, options: List<String>): String? {
        if (!picks.discardArchiveComboPiece || !context.abduction.active(player)) return null
        return missingComboPiece(player, options)
    }

    private fun missingComboPiece(player: PlayerState, options: List<String>): String? {
        val held = player.hand + player.archives
        val wanted = listOf(AbductionCombo.GENEROSITY, AbductionCombo.ABDUCTION)
            .firstOrNull { options.holdsCard(it) && !held.holdsCard(it) } ?: return null
        // the entry as the zone writes it: callers only accept one of [options]
        return options.first { CardKey.id(it) == wanted }
    }

    fun discardReturn(game: GameState, player: PlayerState, options: List<String>): String? =
        if (!picks.discardPickSmart) null else options.maxByOrNull { cardValue.value(it, game, player, false) }

    /**
     * What an archive-from-hand effect hides: key cheats, then "steal all but N" / Doorstep style controllers,
     * then an Arise! with nothing to return yet.
     */
    fun archiveCard(game: GameState, player: PlayerState, hand: List<String>): String? {
        epicQuestArchive(game, player, hand)?.let { return it }
        if (picks.handPickPriorities) return handPicks.archive(game, player, hand) { deadArise(game, player, hand) }
        if (!picks.archiveDeadArise) return null
        hand.firstOrNull { KeyCheat.of(it, context.settings.keys.aoaKeyCheats, context.settings.keys.wcKeyCheats)?.archivedFirst == true }
            ?.let { return it }
        hand.firstOrNull(::isAmberController)?.let { return it }
        return deadArise(game, player, hand)
    }

    /**
     * Epic Quest plan: the least useful card of the goal house goes into the archive (human Griffin logs), until
     * the stock is enough for the count with one spare. Null when the plan does not apply.
     */
    private fun epicQuestArchive(game: GameState, player: PlayerState, hand: List<String>): String? {
        val quest = context.epicQuest
        if (!context.settings.keys.epicQuestStock || !quest.active(player) || !quest.needsMoreStock(player)) return null
        val house = quest.goal?.house ?: return null
        return hand.filter { CardKey.id(it) != "epic-quest" && player.deck.cards.find { c -> c.cardId == CardKey.id(it) }?.effectiveHouse == house }
            .minByOrNull { cardValue.value(it, game, player, asCopy = false) }
    }

    /** An Arise! with nothing to return yet waits in the archives. */
    private fun deadArise(game: GameState, player: PlayerState, hand: List<String>): String? {
        if (!picks.archiveDeadArise) return null
        return hand.firstOrNull {
            context.traits.isAriseCard(it) && arise.worth(game, player).first < picks.ariseMinValue
        }
    }

    fun handDiscard(game: GameState, player: PlayerState, hand: List<String>): String? =
        if (picks.handPickPriorities) handPicks.discard(game, player, hand) else null

    fun topCard(game: GameState, player: PlayerState, top: List<String>): String? =
        if (picks.handPickPriorities) handPicks.take(game, player, top) else null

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
        return library.cardData(id)?.tags?.any(CardTag.STEAL_ALL_BUT, CardTag.REDUCES_AMBER) == true
    }
}
