package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.tactical.CardTraits
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.engine.CardLibrary

/**
 * Infurnace ("purge up to 2 cards from a discard pile; the opponent loses A equal to their bonus icons"): which pile and
 * which cards. Two cases by how much the drain matters to the opponent (each behind its own switch; off, or any other case =
 * the card's default, the larger pile and the biggest bonus icons):
 *  - danger (the opponent is within `infurnaceDangerMargin` of a key): biggest bonus icons first, the more dangerous card first among equals;
 *  - not in danger, at least `infurnaceDrainMin` amber: one card with bonus icons, the second with icons only when its drain
 *    beats the threat of the best card without icons, else that card;
 * "Dangerous" is a prior from the card (power, a Play effect, steal and amber-engine tags), worth `infurnaceThreatWeight` per point.
 */
class PurgeValuation(private val library: CardLibrary, private val settings: AISettings, private val traits: CardTraits) {
    private val s get() = settings.cards

    /** What the card would do for its owner if it came back or stayed in the pile, in amber-like points. */
    fun threat(id: String): Double {
        val card = library.cardData(id) ?: return 0.0
        var t = 0.0
        if (card.type == CardType.CREATURE) {
            t += 0.2 * (card.power ?: 0)
            if (traits.hasPlayEffect(id)) t += 0.8
        }
        val tags = card.tags
        t += when {
            CardTag.SCALING_CONTROL in tags -> 2.0
            CardTag.GREAT_CONTROL in tags || CardTag.STEAL_ALL_BUT in tags -> 1.5
            CardTag.PLAY_STEAL in tags || CardTag.STEAL in tags -> 1.0
            else -> 0.0
        }
        tags.amount(CardTag.AMBER_ENGINE)?.let { t += 0.3 * it }
        return t
    }

    private class Plan(val cards: List<String>, val value: Double)

    private fun pips(id: String) = library.cardData(id)?.amber ?: 0

    /** A creature of our own pile is a target for Exhume, Arise! and the like; purging it costs that. */
    private fun ownLoss(id: String): Double {
        val card = library.cardData(id) ?: return 0.0
        return if (card.type == CardType.CREATURE) 0.3 + 0.15 * (card.power ?: 0) else 0.0
    }

    /** (true = the opponent's pile, the cards) or null when the case is not switched on. */
    fun infurnace(game: GameState, player: PlayerState): Pair<Boolean, List<String>>? {
        if (!(s.infurnaceDangerPick || s.infurnaceMidPick)) return null
        val opponent = game.opponent(player)
        val danger = opponent.amber >= ForgeRules.keyCost(library, game, opponent) - s.infurnaceDangerMargin
        // Below the drain minimum taking only the most dangerous cards lost win rate (-0.83% +-0.25): the drain still pays.
        val case = if (danger) 0 else if (opponent.amber >= s.infurnaceDrainMin) 1 else return null
        if (!(if (case == 0) s.infurnaceDangerPick else s.infurnaceMidPick)) return null
        val theirs = plan(case, opponent.discard, true, opponent.amber)
        val mine = plan(case, player.discard, false, opponent.amber)
        return if (mine.value > theirs.value) false to mine.cards else true to theirs.cards
    }

    private fun plan(case: Int, pile: List<String>, theirs: Boolean, amber: Int): Plan {
        val w = s.infurnaceThreatWeight
        fun danger(id: String) = if (theirs) threat(id) else -ownLoss(id)
        val picks: List<String> = when (case) {
            0 -> pile.sortedWith(compareByDescending<String> { pips(it) }.thenByDescending { danger(it) }).take(2)
            1 -> {
                val withBonus = pile.filter { pips(it) > 0 }.sortedWith(compareByDescending<String> { pips(it) }.thenByDescending { danger(it) })
                val first = withBonus.firstOrNull()
                if (first == null) {
                    if (theirs) pile.sortedByDescending { threat(it) }.take(2) else emptyList()
                } else {
                    val rest = pile.toMutableList().also { it.remove(first) }
                    val second = rest.filter { pips(it) > 0 }.maxByOrNull { pips(it) * 1.0 + 0.01 * danger(it) }
                    val power = if (theirs) rest.filter { pips(it) == 0 }.maxByOrNull { threat(it) } else null
                    val chosen = when {
                        second != null && (power == null || pips(second) >= w * threat(power)) -> second
                        else -> power
                    }
                    listOfNotNull(first, chosen)
                }
            }
            else -> emptyList()
        }
        val drain = minOf(picks.sumOf { pips(it) }, amber).toDouble()
        val value = drain + picks.sumOf { if (theirs) w * threat(it) else -ownLoss(it) }
        return Plan(picks, value)
    }
}
