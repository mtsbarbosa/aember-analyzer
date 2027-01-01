package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.effects.UseRestriction
import com.aember.analyzer.domain.model.BonusIcon
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard

/**
 * Taking a friendly creature back to hand to play it again (Transporter Platform), roughly in amber: its bonus icons and
 * Play: effect once more, healed and rid of the opponent's upgrades, against the amber on it (the opponent gets it), a
 * ready use given up, and the body itself when it cannot be played again this turn.
 */
class ReturnValuation(private val context: AiContext, private val cardValue: CardPlayValuation) {
    private val library = context.library

    fun best(game: GameState, me: PlayerState, candidates: List<InPlayCard>): Pair<InPlayCard, Double>? =
        candidates.map { it to value(game, me, it) }.maxByOrNull { it.second }

    private fun value(game: GameState, me: PlayerState, c: InPlayCard): Double {
        val opp = game.opponent(me)
        val card = library.cardData(c.cardId, me.deck)
        var v = -amberGiven(game, opp, c.capturedAmber)
        if (card == null || c.ownerIndex != me.index || !canReplay(game, me, c, card)) {
            return v - context.creatureValue.creatureWorth(c)
        }
        v += library.bonusIcons(c.key).sumOf { if (it == BonusIcon.AMBER) 1.0 else 0.5 }
        v += playEffect(game, me, c, card)
        v += 0.3 * c.damage + (if (c.stun) 0.5 else 0.0) - (if (c.ward) 0.5 else 0.0)
        v += c.upgrades.sumOf { if (it.ownerIndex == me.index) -0.3 else 1.0 }
        v -= 0.3 * maxOf(0, c.power - c.basePower)
        if (!c.exhausted && !c.stun && c.house == me.activeHouse) v -= context.settings.picks.bounceReadyLoss
        // It comes back on a flank: a creature in the middle of the line loses the center.
        val line = me.creatures
        if (CardTag.WANTS_CENTER in card.tags && line.size > 1 && line.size % 2 == 1 && line[line.size / 2] === c) v -= 1.0
        return v
    }

    private fun amberGiven(game: GameState, opp: PlayerState, held: Int): Double {
        if (held == 0) return 0.0
        val cost = ForgeRules.keyCost(library, game, opp)
        return held + (if (opp.amber < cost && opp.amber + held >= cost) 2.0 else 0.0)
    }

    private fun canReplay(game: GameState, me: PlayerState, c: InPlayCard, card: CatalogCard): Boolean {
        if (context.traits.hasKeyword(c.cardId, "alpha")) return false
        val open = card.house == me.activeHouse ||
            me.typedNonHousePlays.any { it.source != c.instanceId && it.allows(card.house, CardType.CREATURE) }
        if (!open) return false
        val lockedWhenAhead = EffectRegistry.collectUseRestrictions(library, game)
            .any { it.second is UseRestriction.CannotPlayCreaturesWhenAhead }
        return !(lockedWhenAhead && me.creatures.size - 1 > game.opponent(me).creatures.size)
    }

    private fun playEffect(game: GameState, me: PlayerState, c: InPlayCard, card: CatalogCard): Double {
        val tags = card.tags
        if (!tags.any(CardTag.PLAY, CardTag.PLAY_COMBINED)) return 0.0
        if (CardTag.HARMFUL_PLAY in tags && CardTag.STEALS !in tags) return -0.5
        val opp = game.opponent(me)
        // A steal is amber for us and amber off them; the amber on the creature is theirs again by then.
        tags.amount(CardTag.STEAL)?.let { return 2.0 * minOf(it, opp.amber + c.capturedAmber) }
        if (CardTag.KEY_COST in tags && CardTag.EXALTS !in tags) return keyTax(game, opp)
        if (CardTag.ALLOWS_OFF_HOUSE_PLAY in tags) return offHouse(me, card)
        return cardValue.triggerValue(card, game, me)
    }

    /** "Keys cost +2A next turn" again: it counts when it puts a key out of reach. */
    private fun keyTax(game: GameState, opp: PlayerState): Double {
        val cost = ForgeRules.keyCost(library, game, opp) + opp.keyCostNextTurnBonus
        return when {
            opp.amber >= cost + 2 -> 0.0
            opp.amber >= cost -> 4.0
            opp.amber >= cost - 2 -> 1.0
            else -> 0.0
        }
    }

    /** Another off-house play, when a creature in hand can take it. */
    private fun offHouse(me: PlayerState, card: CatalogCard): Double = if (me.hand.any {
            val other = library.cardData(it, me.deck)
            other != null && other.type == CardType.CREATURE && other.house != me.activeHouse && other.house != card.house
        }) 1.0 else 0.0
}
