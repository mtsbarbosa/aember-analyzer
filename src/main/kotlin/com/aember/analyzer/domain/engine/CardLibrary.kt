package com.aember.analyzer.domain.engine

import com.aember.analyzer.domain.engine.dsl.EffectResolver
import com.aember.analyzer.domain.engine.fidelity.FidelityLevel
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.model.BonusIcon
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.CardType
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.TagChanges
import java.util.concurrent.ConcurrentHashMap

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

    fun scriptFor(cardId: String): CardScript = scripts[CardKey.id(cardId)] ?: VanillaCardScript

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

    /**
     * The catalog card of a card id or of a zone's [CardKey]. Its `amber` is the number of amber bonus icons of that
     * copy (keyteki `bonusIcons`), printed and enhanced.
     */
    fun cardData(cardId: String): CatalogCard? {
        val id = CardKey.id(cardId)
        val data = catalog[id] ?: return null
        if (id.length == cardId.length) return data
        return enhanced.getOrPut(cardId) {
            val extra = CardKey.enhancements(cardId).count { it == BonusIcon.AMBER }
            if (extra == 0) data else data.copy(amber = data.amber + extra)
        }
    }

    private val enhanced = ConcurrentHashMap<String, CatalogCard>()

    /** The bonus icons of the copy [key], in the order they resolve: the printed amber, then the enhancements. */
    fun bonusIcons(key: String): List<BonusIcon> {
        val printed = catalog[CardKey.id(key)]?.amber ?: 0
        return List(printed) { BonusIcon.AMBER } + CardKey.enhancements(key)
    }

    /**
     * The card as [deck] holds it: it belongs to the house the deck lists it under, which for a maverick, an
     * anomaly or a card printed in several houses is not the catalog's. Use this wherever the house of a card in a
     * player's hand, discard or deck matters.
     */
    fun cardData(cardId: String, deck: Deck): CatalogCard? {
        val data = cardData(cardId) ?: return null
        val house = deck.houseOf(CardKey.id(cardId)) ?: return data
        return if (house == data.house) data else data.copy(house = house)
    }

    fun fidelityFor(cardId: String): FidelityLevel {
        return scriptFor(cardId).fidelity().level
    }
}
