package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.engine.lowercaseCardText
import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.domain.model.CatalogCard

/** What a creature on the board is worth, and how much its text controls the opponent's amber. */
class CreatureValuation(
    private val library: CardLibrary,
    private val settings: AISettings
) {

    /**
     * Creature worth used by both fight evaluation and wipe deltas:
     * power + captured amber + keywords + amber-control text threat.
     */
    fun creatureWorth(creature: InPlayCard): Double {
        var worth = creature.power * 0.1 + creature.capturedAmber * 0.5
        if (creature.hasKeyword(Keyword.SKIRMISH)) worth += 1.0
        if (creature.hasKeyword(Keyword.HAZARDOUS)) worth += 1.0
        if (creature.hasKeyword(Keyword.ELUSIVE)) worth += 0.5
        if (creature.hasKeyword(Keyword.TAUNT)) worth += 0.5
        if (creature.hasKeyword(Keyword.ASSAULT)) worth += 0.5
        worth += amberControlThreat(library.cardData(creature.cardId)) * settings.core.amberControlThreatWeight
        return worth
    }

    /**
     * Detects ongoing amber-control effects from card text.
     * Higher values make the AI prioritize removing lock/tax creatures
     * like Ether Spider, Drumble, and Grabber-Jammer.
     */
    fun amberControlThreat(catalog: CatalogCard?): Double {
        if (catalog == null) return 0.0
        val text = catalog.text.lowercaseCardText()

        if (text.contains("cannot forge")) return 2.0

        if (text.contains("gains amber") && text.contains("capture")) return 1.8

        if (text.contains("keys cost") || (text.contains("forge") && text.contains("additional") && text.contains("amber"))) {
            return 1.5
        }

        val hasRecurringTrigger = text.contains("reap:") || text.contains("fight:") || text.contains("action:")
        if (hasRecurringTrigger && text.contains("amber") && (text.contains("steal") || text.contains("capture"))) {
            return 1.2
        }

        if (text.contains("amber") && (text.contains("steal") || text.contains("capture") || text.contains("opponent loses"))) {
            return 0.5
        }

        return 0.0
    }
}
