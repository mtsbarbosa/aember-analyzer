package com.aember.analyzer.domain.engine

import com.aember.analyzer.domain.engine.dsl.EffectResolver
import com.aember.analyzer.domain.engine.fidelity.FidelityLevel
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.TagChanges

/** The script [library] found for [cardId]. */
class FoundScript(val library: CardLibrary, val cardId: String, val script: CardScript)

/**
 * Registry of hand-ported card behaviors. Unknown cards fall back to a vanilla script that
 * does nothing, so the engine can still run games while card coverage is incomplete.
 */
class CardLibrary(
    private val catalog: Map<String, CatalogCard>
) {

    private val scripts: MutableMap<String, CardScript> = mutableMapOf()

    /** The DSL resolver created by [com.aember.analyzer.infrastructure.config.buildCoreCardLibrary], if any. */
    var dslResolver: EffectResolver? = null

    fun register(cardId: String, script: CardScript) {
        scripts[cardId] = script
    }

    fun scriptFor(cardId: String): CardScript = scripts[cardId] ?: VanillaCardScript

    /** The script of a card in play; a creature whose text box is blank (Shadow of Dis) behaves as vanilla. */
    fun scriptOf(card: InPlayCard): CardScript {
        if (card.blanked) return VanillaCardScript
        val id = card.copyOf ?: card.cardId
        val found = card.foundScript?.takeIf { it.library === this && it.cardId == id }
            ?: FoundScript(this, id, scriptFor(id)).also { card.foundScript = it }
        val script = found.script
        // A creature card played as an upgrade runs the upgrade text, not its creature text.
        if (card.type == CardType.UPGRADE && catalog[card.cardId]?.type == CardType.CREATURE)
            return script.upgradeMode() ?: script
        if (card.gainedText.isNotEmpty()) return GainedTextScript(script, card.gainedText.map { scriptFor(it) })
        return script
    }

    /**
     * A view of this library whose catalog cards carry changed tags (same scripts and resolver). For an AI variant
     * that reads other tags than the file gives (`tags` setting); the engine keeps using the original library.
     */
    fun withTags(changes: TagChanges): CardLibrary {
        if (changes.isEmpty) return this
        val view = CardLibrary(changes.applyTo(catalog))
        view.scripts.putAll(scripts)
        view.dslResolver = dslResolver
        return view
    }

    fun registeredIds(): Set<String> = scripts.keys.toSet()

    fun cardData(cardId: String): CatalogCard? = catalog[cardId]

    /**
     * The card as [deck] holds it: a maverick or anomaly belongs to the house the deck lists it under, not the
     * printed one. Use this wherever the house of a card in a player's hand, discard or deck matters.
     */
    fun cardData(cardId: String, deck: Deck): CatalogCard? {
        val data = catalog[cardId] ?: return null
        if (!deck.hasMovedCards) return data
        val moved = deck.cards.firstOrNull { it.cardId == cardId && (it.maverick || it.anomaly) } ?: return data
        return data.copy(house = moved.effectiveHouse)
    }

    fun fidelityFor(cardId: String): FidelityLevel {
        return scriptFor(cardId).fidelity().level
    }
}
