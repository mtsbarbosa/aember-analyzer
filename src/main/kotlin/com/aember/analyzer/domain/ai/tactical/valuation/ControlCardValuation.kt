package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.dsl.*
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState


/** Control cards: when their condition is met, and what a steal in the opponent's deck puts at risk. */
class ControlCardValuation(
    private val library: CardLibrary,
    private val settings: AISettings
) {

    /** Condition state of a card whose effect is wasted unless the board/amber situation fits. */
    data class ConditionalCard(
        val useful: Boolean,
        val worthHolding: Boolean,
        val note: String,
        val playBonus: Double = 0.0,
        /** Held by its own switch; the other cards are held only with `conditionalHold`. */
        val ownSwitch: Boolean = false
    )

    /**
     * Too Much to Protect needs `tmtpMinSteal` stealable amber (default 3: opponent 9+), Fogbank needs an enemy board that
     * would fight us, Shatter Storm needs `shatterStormMinTaken` amber to take. (Lash of Broken Dreams is a reusable
     * artifact, so it is fine to play at any time.)
     * Null for cards without a situational condition.
     */
    fun conditionalCard(cardId: String, game: GameState, player: PlayerState): ConditionalCard? {
        val opp = game.opponent(player)
        return when (CardKey.id(cardId)) {
            "too-much-to-protect" -> {
                val steal = (opp.amber - 6).coerceAtLeast(0)
                val combo = settings.keys.tmtpComboDeny && steal >= 1 && steal < settings.keys.tmtpMinSteal &&
                    tmtpComboDeniesForge(game, player)
                ConditionalCard(
                    useful = !settings.keys.tmtpHold || steal >= settings.keys.tmtpMinSteal || combo,
                    worthHolding = true,
                    note = "opp amber ${opp.amber}, steals $steal" + if (combo) ", hand denies the forge" else "",
                    playBonus = if (combo) settings.keys.tmtpComboBonus else 0.0
                )
            }
            "fogbank" -> if (!settings.keys.fogbankHold) null else ConditionalCard(
                useful = opp.creatures.size >= 2 && player.creatures.isNotEmpty(),
                worthHolding = opp.creatures.isNotEmpty() || player.creatures.isNotEmpty(),
                note = "creatures own ${player.creatures.size} enemy ${opp.creatures.size}"
            )
            "shatter-storm" -> if (!settings.keys.shatterStormHold) null else {
                val taken = minOf(opp.amber, 3 * player.amber)
                ConditionalCard(
                    useful = taken >= settings.keys.shatterStormMinTaken,
                    worthHolding = true,
                    note = "own amber ${player.amber}, opp amber ${opp.amber}, takes $taken",
                    ownSwitch = true
                )
            }
            else -> null
        }
    }

    /**
     * Human Kadence rule: Too Much to Protect leaves the opponent at 6, which still forges at cost 6,
     * so at 7-8 it is only worth playing when the other steal / capture / lose / Doorstep cards that can
     * be played this turn (active house) take the opponent below their key cost after it.
     */
    private fun tmtpComboDeniesForge(game: GameState, player: PlayerState): Boolean {
        val opp = game.opponent(player)
        val house = player.activeHouse ?: library.cardData("too-much-to-protect", player.deck)?.house
        var remaining = 6
        var skippedSelf = false
        for (id in player.hand) {
            if (CardKey.id(id) == "too-much-to-protect" && !skippedSelf) { skippedSelf = true; continue }
            if (library.cardData(id, player.deck)?.house != house) continue
            val effect = (library.scriptFor(id) as? DslCardScript)?.definition?.playEffect ?: continue
            remaining = amberAfter(effect, remaining)
        }
        return remaining < ForgeRules.keyCost(library, game, opp)
    }

    /** Opponent amber left after [effect] (steals, captures from the opponent, losses, Doorstep caps). */
    private fun amberAfter(effect: Effect, amber: Int): Int = when (effect) {
        is StealAmber -> (amber - effect.amount).coerceAtLeast(0)
        is CaptureAmber -> if (effect.from == OpponentPlayer) (amber - effect.amount).coerceAtLeast(0) else amber
        is LoseAmberOpponent -> (amber - effect.amount).coerceAtLeast(0)
        is LoseAmber -> if (effect.player == OpponentPlayer) (amber - effect.amount).coerceAtLeast(0) else amber
        is ReduceAmberTo -> if (amber >= effect.threshold) minOf(amber, effect.cap) else amber
        is Sequence -> effect.effects.fold(amber) { a, e -> amberAfter(e, a) }
        else -> amber
    }

    /**
     * Risk-weighted cost of adding [gain] amber to a bank that a "steal all but N" card in the opponent's deck
     * could take (owner notes: against Too Much to Protect style decks the bank is kept to 7-8, even when that
     * is not effective). Only the amber above N is exposed; the chance that a copy is in the opponent's hand is
     * estimated from their decklist minus the cards visible in play, discard and purged.
     */
    fun bankExposurePenalty(game: GameState, player: PlayerState, gain: Int): Double {
        if (gain <= 0) return 0.0
        val opp = game.opponent(player)
        val visible = (opp.discard.map(CardKey::id) + opp.purged.map(CardKey::id) + opp.creatures.map { it.cardId } + opp.artifacts.map { it.cardId })
            .groupingBy { it }.eachCount().toMutableMap()
        var unseen = 0
        var risk = 0.0
        var keep = Int.MAX_VALUE
        for (dc in opp.deck.cards) {
            val seen = visible[dc.cardId] ?: 0
            val left = (dc.count - seen).coerceAtLeast(0)
            if (left == 0) continue
            visible[dc.cardId] = (seen - dc.count).coerceAtLeast(0)
            unseen += left
            val n = library.cardData(dc.cardId)?.tags?.amount(CardTag.STEAL_ALL_BUT) ?: continue
            risk += left
            keep = minOf(keep, n)
        }
        if (unseen == 0 || risk == 0.0) return 0.0
        val pInHand = minOf(1.0, risk * opp.hand.size.coerceAtLeast(1) / unseen)
        val exposed = (player.amber + gain - keep).coerceAtLeast(0) - (player.amber - keep).coerceAtLeast(0)
        return settings.keys.bankRestraintWeight * pInHand * exposed
    }
}
