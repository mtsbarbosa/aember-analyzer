package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.effects.EffectRegistry
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.Keyword
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.engine.model.hasKeyword
import com.aember.analyzer.domain.model.CatalogCard

/** What a creature on the board is worth, and how much its text controls the opponent's amber. */
class CreatureValuation(
    private val library: CardLibrary,
    private val settings: AISettings
) {

    /** The match being decided, set by [com.aember.analyzer.domain.ai.TacticalAI]; for threats that grow with a zone. */
    var game: GameState? = null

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
        worth += archiveTaxThreat(creature)
        return worth
    }

    /**
     * The amber that comes back to us if we give [creature] away: what is on it, or the loss of it when we could have
     * spent it (`cards.giveAwayKeepsSpendable`).
     */
    fun amberRegained(game: GameState, player: PlayerState, creature: InPlayCard): Int {
        val ours = settings.cards.giveAwayKeepsSpendable &&
            EffectRegistry.keyForgeAmberOnCards(library, game, player).any { it.first === creature }
        return if (ours) -creature.capturedAmber else creature.capturedAmber
    }

    /** Of our own creatures, the one to hand over: the most amber regained, then the least worth apart from amber. */
    fun creatureToGive(game: GameState, player: PlayerState, candidates: List<InPlayCard>): InPlayCard? =
        candidates.maxWithOrNull(
            compareBy<InPlayCard> { amberRegained(game, player, it) }.thenByDescending { bodyWorth(it) })

    /** [creatureWorth] without the amber on the creature. */
    fun bodyWorth(creature: InPlayCard): Double = creatureWorth(creature) - creature.capturedAmber * 0.5

    private fun archiveTaxThreat(creature: InPlayCard): Double {
        val perCard = settings.combat.archiveTaxWorthPerCard
        if (perCard == 0.0 || library.cardData(creature.cardId)?.tags?.contains(CardTag.ARCHIVE_TAX) != true) return 0.0
        val owner = game?.players?.getOrNull(creature.controllerIndex) ?: return 0.0
        return perCard * owner.archives.size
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
