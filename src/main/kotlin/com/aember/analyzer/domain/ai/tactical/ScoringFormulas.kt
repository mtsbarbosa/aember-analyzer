package com.aember.analyzer.domain.ai.tactical

import com.aember.analyzer.domain.engine.lowercaseCardText
import com.aember.analyzer.domain.engine.CardPattern
import com.aember.analyzer.domain.ai.settings.CardRuleSettings
import com.aember.analyzer.domain.ai.settings.ChoiceSettings
import com.aember.analyzer.domain.ai.settings.CombatSettings
import com.aember.analyzer.domain.ai.settings.CoreWeights
import com.aember.analyzer.domain.ai.settings.KeyRaceSettings
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard

/** Numbers and facts in, score out. */
object ScoringFormulas {

    fun forgeUrgency(amber: Int, core: CoreWeights): Double = when {
        amber >= 6 -> 0.0 // already forging this turn, extra amber less urgent
        amber >= core.forgeUrgencyThreshold -> core.forgeUrgencyBonus
        amber >= core.forgeUrgencyThreshold - 1 -> core.secondKeyUrgencyBonus
        else -> 0.0
    }

    /** Slightly prefer cards that help forge when close. */
    fun forgeBonus(amber: Int, pips: Int, core: CoreWeights): Double =
        if (amber >= core.forgeUrgencyThreshold) pips * core.forgeUrgencyBonus * 0.2 else 0.0

    /** Effervescent Principle halves both banks: the penalty (negative: a bonus) for the swing it gives. */
    fun halvingAdjust(opponentAmber: Int, ownAmber: Int, keys: KeyRaceSettings): Double {
        val swing = opponentAmber / 2 - ownAmber / 2
        return if (swing < keys.halvingMinSwing) (keys.halvingMinSwing - swing) * keys.halvingPenaltyPerPoint
        else -minOf(keys.halvingBonusCap, (swing - keys.halvingMinSwing + 1) * keys.halvingBonusPerPoint)
    }

    /** Jammer Pack (+2 key cost): worth most when the opponent could forge now and not after it. */
    fun jammerAdjust(opponentAmber: Int, opponentKeyCost: Int, keys: KeyRaceSettings): Double = when {
        opponentAmber >= opponentKeyCost - 1 && opponentAmber < opponentKeyCost + 2 -> keys.jammerDenyBonus
        opponentAmber <= keys.jammerEarlyAmber -> -keys.jammerEarlyPenalty
        else -> 0.0
    }

    /** Cards counting ready creatures: ahead of the reaps when that pays, else not wasted. */
    fun readyCountAdjust(ready: Int, opponentAmber: Int, type: CardType, cards: CardRuleSettings): Double {
        val gain = minOf(ready, opponentAmber)
        return when {
            gain > 0 -> cards.readyCountBonus + 0.5 * gain
            type == CardType.ACTION -> -cards.readyCountWastePenalty
            else -> 0.0
        }
    }

    fun reapStealAdjust(worthIt: Boolean, reapers: Int, combat: CombatSettings): Double =
        if (worthIt) combat.reapStealBonus + 0.5 * reapers else -combat.reapStealWastePenalty

    /** How long an upgrade's host is expected to live; Reap: upgrades also want a creature that can reap now. */
    fun upgradeHostScore(host: InPlayCard, grantsReap: Boolean, picks: ChoiceSettings): Double {
        val survival = (if (host.hasKeyword(Keyword.ELUSIVE)) 1.5 else 0.0) + minOf(host.power, 9) * 0.15 +
            host.armor * 0.3 + (if (host.stun) -0.4 else 0.0) - host.damage * 0.1
        val ready = if (!host.exhausted && !host.stun) picks.upgradeReadyBonus else 0.0
        return if (grantsReap) ready + 0.5 * survival * picks.upgradeSurvivalWeight
        else survival * picks.upgradeSurvivalWeight
    }

    /** The flank a high-value creature should take to sit next to a protector already on a flank. */
    fun preferredPlacement(protectorIndices: List<Int>, boardSize: Int): Int {
        val left = protectorIndices.minOrNull() == 0
        val right = protectorIndices.maxOrNull() == boardSize - 1
        return when {
            left && right -> if (boardSize <= 2) 0 else boardSize
            left -> 0
            else -> boardSize
        }
    }

    /** Steal / capture / loss effects are wasted when the opponent has no amber. */
    fun opponentAmberPenalty(catalog: CatalogCard, opponentAmber: Int, keys: KeyRaceSettings): Double {
        if (opponentAmber > 0) return 0.0
        val text = catalog.text.lowercaseCardText()
        // Card text writes amber as the <A> symbol ("Steal 1<A>"), never as the word.
        val mentionsAmber = text.contains("amber") || text.contains("<a>")
        val takesOpponentAmber = text.contains("opponent loses") || text.contains("steal") || text.contains("capture")
        if (!mentionsAmber || !takesOpponentAmber) return 0.0
        // "If this damage destroys that creature, steal 1<A>": the steal is a bonus, the card still works.
        if (CONDITIONAL_BONUS.containsMatchIn(text)) return 0.0
        // A body or artifact keeps its board value; only actions are fully wasted.
        return if (catalog.type == CardType.ACTION) keys.oppAmberWasteAction else keys.oppAmberWasteBody
    }

    /** Removal cards without enough worthwhile targets on the board. */
    fun removalTargetPenalty(catalog: CatalogCard, totalCreatures: Int, enemyCreatures: Int): Double {
        val text = catalog.text.lowercaseCardText()
        val isBouncingDeathquark = text.contains("destroy a creature") && text.contains("destroy another creature")
        if (isBouncingDeathquark && totalCreatures < 2) return 0.8
        val isNeutronShark = catalog.id == "neutron-shark" ||
            (text.contains("destroy a creature") && text.contains("destroy the top card of your deck"))
        if (isNeutronShark && totalCreatures < 1) return 0.8
        // Generic one-shot removal is slightly worse into an empty board.
        return if (text.contains("destroy a creature") && enemyCreatures == 0) 0.4 else 0.0
    }

    /** A card that also hands the steal back when it leaves play only pays when the opponent has that much. */
    fun leaveStealPenalty(tax: Int?, opponentAmber: Int, ownAmber: Int, cards: CardRuleSettings): Double {
        if (tax == null) return 0.0
        val pays = if (cards.leaveStealNeedsLead) opponentAmber - ownAmber >= tax else opponentAmber >= tax
        return if (pays) 0.0 else cards.leaveStealPenalty
    }

    /** Cards that reward playing many cards of their house this turn (Library Access, Wild Wormhole). */
    fun chainSynergyBonus(catalog: CatalogCard, sameHouseInHand: Int): Double {
        val text = catalog.text.lowercaseCardText()
        return when {
            text.contains("each time you play a") && text.contains("draw a card") -> sameHouseInHand * 0.3
            text.contains("play the top card of your deck") -> sameHouseInHand * 0.15
            else -> 0.0
        }
    }

    private val CONDITIONAL_BONUS = CardPattern("""\bif [^.]*(destroy|damage|you do)[^.]*,\s*(steal|capture)""")
}
