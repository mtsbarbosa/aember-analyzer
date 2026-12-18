package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.model.CardTag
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
        worth += lockThreat(creature.cardId)
        worth += engineThreat(creature.cardId)
        return worth
    }

    private fun engineThreat(cardId: String): Double {
        val combat = settings.combat
        if (!combat.engineTargets) return 0.0
        val level = library.cardData(cardId)?.tags?.amount(CardTag.AMBER_ENGINE) ?: return 0.0
        return level * combat.engineWorthPerLevel
    }

    private fun lockThreat(cardId: String): Double {
        val combat = settings.combat
        if (!combat.lockTargets) return 0.0
        val level = library.cardData(cardId)?.tags?.amount(CardTag.LOCKS_OPPONENT) ?: return 0.0
        return level * combat.lockWorthPerLevel
    }

    /**
     * Detects ongoing amber-control effects from card tags.
     * Higher values make the AI prioritize removing lock/tax creatures
     * like Ether Spider, Drumble, and Grabber-Jammer.
     */
    fun amberControlThreat(catalog: CatalogCard?): Double {
        if (catalog == null) return 0.0
        val tags = catalog.tags

        if (CardTag.BLOCKS_FORGE in tags) return 2.0

        if (CardTag.CAPTURES_AMBER_GAINS in tags) return 1.8

        if (CardTag.KEY_COST in tags) return 1.5

        // The two amber cases ask for the word, which hardly any card uses: see AGENTS.md before changing it.
        val takes = CardTag.AMBER_WORD in tags && tags.any(CardTag.STEALS, CardTag.CAPTURES)
        if (takes && tags.any(CardTag.REAP, CardTag.FIGHT, CardTag.ACTION)) return 1.2

        if (takes || (CardTag.AMBER_WORD in tags && CardTag.DRAINS_OPPONENT in tags)) return 0.5

        return 0.0
    }
}
