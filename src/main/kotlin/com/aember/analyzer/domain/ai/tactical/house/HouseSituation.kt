package com.aember.analyzer.domain.ai.tactical.house

import com.aember.analyzer.domain.ai.tactical.play.AmberRules
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.SituationalTag
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.CardTraits
import com.aember.analyzer.domain.ai.tactical.ScoringFormulas
import com.aember.analyzer.domain.ai.tactical.effectiveHouseOf
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.ai.tactical.removalPenalty
import com.aember.analyzer.domain.ai.tactical.valuation.FlowersValuation
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.House

/**
 * Reads the board and the key race for a house: reach a key, deny when behind, answer a threatening board,
 * and discount cards that cannot do anything right now.
 */
class HouseSituation(private val context: AiContext) {
    private val library = context.library
    private val settings = context.settings.house
    private val wipes = context.settings.wipes

    private data class Turn(
        val game: GameState,
        val house: House,
        val player: PlayerState,
        val opponent: PlayerState,
        val keyCost: Int,
        val hand: List<Pair<String, CatalogCard>>
    )

    private data class Term(val value: Double, val note: String)

    /** The score adjustment and a short explanation for the log. */
    fun read(game: GameState, house: House): Pair<Double, String> {
        if (!settings.houseSituational) return 0.0 to ""
        val turn = turn(game, house)
        val terms = listOfNotNull(
            keyProximity(turn), race(turn), stealAllBut(turn), forgeAnswer(turn), flowers(turn),
            threat(turn), deadCards(turn), forgeSkip(turn), harmfulUpgrades(turn),
            chargeKey(turn),
            halvingDenial(turn)
        )
        return terms.fold(0.0) { total, term -> total + term.value } to terms.joinToString(" ") { it.note }
    }

    private fun turn(game: GameState, house: House): Turn {
        val player = game.activePlayer()
        val hand = player.hand.mapNotNull { id ->
            val card = library.cardData(id)
            if (player.effectiveHouseOf(id) == house && card != null) id to card else null
        }
        return Turn(game, house, player, game.opponent(),
            ForgeRules.keyCost(library, game, player), hand)
    }

    /** Effervescent Principle denies a forge without stealing, so [race] does not count it. */
    private fun halvingDenial(turn: Turn): Term? {
        if (context.settings.cards.halvingDenyForge <= 0.0) return null
        if (turn.hand.none { CardKey.id(it.first) == "effervescent-principle" }) return null
        val bonus = AmberRules.halvingDenial(context, turn.game, turn.player, turn.opponent)
        return if (bonus > 0.0) Term(bonus, "deniesForge+${format(bonus)}") else null
    }

    private fun forgeSkip(turn: Turn): Term? {
        val bonus = settings.houseForgeSkipBonus
        if (bonus <= 0.0 || turn.player.amber < turn.keyCost) return null
        val stuck = turn.player.artifacts.any {
            !it.exhausted && it.house == turn.house &&
                library.cardData(it.cardId)?.tags?.contains(CardTag.SKIPS_OWN_FORGE) == true
        }
        return if (stuck) Term(bonus, "freeForge+${format(bonus)}") else null
    }

    private fun harmfulUpgrades(turn: Turn): Term? {
        val weight = settings.houseHarmUpgradeWeight
        if (weight <= 0.0) return null
        fun worn(player: PlayerState) = player.creatures.filter { creature ->
            creature.upgrades.any {
                val card = library.cardData(it.cardId)
                card != null && card.house == turn.house && CardTag.HARMS_HOST in card.tags
            }
        }.sumOf { 1.0 + context.creatureValue.creatureWorth(it) }
        val value = (worn(turn.opponent) - worn(turn.player)) * weight
        return if (value != 0.0) Term(value, "harmUpgrade${if (value > 0) "+" else ""}${format(value)}") else null
    }

    private fun chargeKey(turn: Turn): Term? {
        val weight = settings.houseChargeKeyWeight
        if (weight <= 0.0) return null
        val value = turn.player.artifacts.filter {
            it.house == turn.house && library.cardData(it.cardId)?.tags?.contains(CardTag.CHARGES_KEY) == true
        }.sumOf { (1 + it.capturedAmber) * weight }
        return if (value > 0) Term(value, "chargeKey+${format(value)}") else null
    }

    /** Ready reapers + amber icons that can fund a key. */
    private fun keyProximity(turn: Turn): Term? {
        val player = turn.player
        val reapers = player.creatures.count { !it.exhausted && !it.stun && it.house == turn.house }
        val pips = turn.hand.sumOf { it.second.amber }
        val expected = reapers + pips
        if (expected <= 0 || player.amber >= turn.keyCost) return null
        var bonus = expected * settings.houseAmberWeight * (player.amber.toDouble() / turn.keyCost)
        if (player.amber + expected >= turn.keyCost) {
            bonus += settings.houseKeyBonus
            if (player.keys == 2) bonus += settings.houseWinningKeyBonus
        }
        return if (bonus > 0) Term(bonus, "key+${format(bonus)}(reap $reapers pips $pips)") else null
    }

    /** Steal / capture / denial when the opponent leads or threatens a key. */
    private fun race(turn: Turn): Term? {
        val opponent = turn.opponent
        val threatensKey = opponent.amber >= turn.keyCost - 2
        val behind = opponent.keys > turn.player.keys || opponent.amber > turn.player.amber + 2
        if (!(threatensKey || behind) || opponent.amber <= 0) return null
        val blocked = stealsBlocked(opponent)
        val denial = turn.hand.count { (_, card) -> isDenial(card) && !(blocked && onlySteals(card)) }
        if (denial <= 0) return null
        val bonus = denial * settings.houseDenialBonus * (if (threatensKey) 1.0 else 0.5)
        return Term(bonus, "deny+${format(bonus)}($denial)")
    }

    private fun stealsBlocked(opponent: PlayerState): Boolean =
        settings.blockedStealHouse && opponent.amberCannotBeStolen

    /** Takes amber by stealing and by nothing else (capture, drain and lockout still work while steals are blocked). */
    private fun onlySteals(card: CatalogCard): Boolean = CardTag.STEALS in card.tags &&
        CardTag.CAPTURES !in card.tags && CardTag.DRAINS_OPPONENT !in card.tags && CardTag.LOCKOUT !in card.tags

    private fun isDenial(card: CatalogCard): Boolean {
        return context.creatureValue.amberControlThreat(card) > 0 ||
            (settings.houseDenialSymbol && CardTraits.symbolAmberDenial(card.tags)) ||
            CardTag.LOCKOUT in card.tags
    }

    /**
     * "Steal all but N" cards (Too Much to Protect) are worth what they would take: a house choice that lets the
     * opponent keep a 10+ bank while the card sits in hand is a missed turn.
     */
    private fun stealAllBut(turn: Turn): Term? {
        if (!settings.houseStealAware || stealsBlocked(turn.opponent)) return null
        val stealable = turn.hand.sumOf { (_, card) ->
            val keep = card.tags.amount(CardTag.STEAL_ALL_BUT)
            if (keep == null) 0 else (turn.opponent.amber - keep).coerceAtLeast(0)
        }
        if (stealable <= 0) return null
        val bonus = minOf(settings.houseStealCap, stealable * settings.houseStealWeight)
        return Term(bonus, "steal+${format(bonus)}($stealable)")
    }

    /** Soldiers to Flowers pays far more than its bonus icon when the discard pile is full. */
    private fun flowers(turn: Turn): Term? {
        if (settings.houseFlowersWeight <= 0.0
            || turn.hand.none { CardKey.id(it.first) == "soldiers-to-flowers" }) return null
        val gain = FlowersValuation.gain(library, turn.player, turn.opponent)
        if (gain <= 1) return null
        val bonus = minOf(settings.houseFlowersCap, (gain - 1) * settings.houseFlowersWeight)
        return Term(bonus, "flowers+${format(bonus)}($gain)")
    }

    /** The opponent forges next turn unless we act, and what we hold in this house is enough to stop it. */
    private fun forgeAnswer(turn: Turn): Term? {
        if (!settings.houseForgeAnswers) return null
        val theirCost = ForgeRules.keyCost(library, turn.game, turn.opponent)
        val bank = turn.opponent.amber
        if (bank < theirCost) return null
        val removed = turn.hand.sumOf { (id, _) -> amberRemoved(turn, id) }
        if (removed == 0 || bank - removed >= theirCost) return null
        return Term(settings.houseForgeAnswerBonus,
            "answer+${format(settings.houseForgeAnswerBonus)}($removed of $bank)")
    }

    private fun amberRemoved(turn: Turn, id: String): Int {
        val bank = turn.opponent.amber
        return when (CardKey.id(id)) {
            "drumble" -> if (bank >= 7) bank else 0
            "shatter-storm" -> minOf(bank, 3 * turn.player.amber)
            "hypnotic-command" ->
                if (turn.opponent.creatures.isEmpty()) 0
                else minOf(bank, turn.player.creatures.count { it.house == House.MARS })
            else -> 0
        }
    }

    /** Removal and favorable wipes when the enemy board outweighs ours. */
    private fun threat(turn: Turn): Term? {
        val enemyWorth = turn.opponent.creatures.sumOf { context.creatureValue.creatureWorth(it) }
        val ownWorth = turn.player.creatures.sumOf { context.creatureValue.creatureWorth(it) }
        val pressure = (enemyWorth - ownWorth).coerceAtLeast(0.0)
        var threat = 0.0
        turn.hand.forEach { (id, card) -> threat += cardThreat(turn, id, card, pressure) }
        if (wipes.bounceCaptured) {
            val bounce = turn.hand.sumOf { (id, _) -> context.wipeValue.bounceValue(id, turn.game) }
            if (bounce > 0) threat += bounce
        }
        return if (threat > 0) Term(threat, "threat+${format(threat)}") else null
    }

    private fun cardThreat(turn: Turn, id: String, card: CatalogCard, pressure: Double): Double {
        val tag = context.wipeValue.tagFor(card)
        if (tag != null && wipes.situationalValuation) {
            val net = wipeNet(turn.game, tag, id) - context.wipeValue.wipeChainCost(id)
            return if (net > 0) minOf(wipes.wipeFavorCap, net * wipes.wipeFavorBonus) else 0.0
        }
        if (!isRemoval(card) || turn.opponent.creatures.isEmpty()) return 0.0
        return minOf(settings.houseThreatCap, pressure * settings.houseThreatWeight)
    }

    private fun isRemoval(card: CatalogCard): Boolean = card.tags.any(
        CardTag.DESTROY_A_CREATURE, CardTag.DEALS_DAMAGE, CardTag.RETURNS_ENEMY_CREATURE, CardTag.STUN
    )

    /** Effects that cannot do anything right now do not count as a playable card. */
    private fun deadCards(turn: Turn): Term? {
        var dead = 0.0
        turn.hand.forEach { (id, card) -> dead += deadness(turn, id, card) }
        if (dead <= 0) return null
        val penalty = dead * context.settings.core.playCardWeight
        return Term(-penalty, "dead-${format(penalty)}")
    }

    private fun deadness(turn: Turn, id: String, card: CatalogCard): Double {
        var d = ScoringFormulas.opponentAmberPenalty(card,
            turn.opponent.amber, context.settings.keys) +
            removalPenalty(card, turn.game)
        val tag = context.wipeValue.tagFor(card)
        if (tag != null && wipes.situationalValuation && wipeNet(turn.game, tag, id) <= 0) d += 0.5
        return d
    }

    private fun wipeNet(game: GameState, tag: SituationalTag, id: String): Double =
        if (tag == SituationalTag.WIPE_FULL) context.wipeValue.wipeDelta(game, tag, id)
        else context.wipeValue.wipeImpact(id, game)?.let { it.first - it.second } ?: 0.0
}
