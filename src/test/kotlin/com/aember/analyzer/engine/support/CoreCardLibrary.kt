package com.aember.analyzer.engine.support

import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.dsl.GreedyTargetChooser
import com.aember.analyzer.domain.engine.dsl.TargetChooser
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.infrastructure.config.buildCoreCardLibrary
import com.aember.analyzer.infrastructure.persistence.JsonCardCatalogLoader
import com.fasterxml.jackson.databind.ObjectMapper

/**
 * Builds the real Core-set [CardLibrary] (catalog + generated DSL + manual scripts) without
 * Spring, so parity tests run the exact production card implementations.
 *
 * The catalog comes from the keyteki Master Vault data (same source the app seeds from);
 * override the location with the `KEYTEKI_DATA_PATH` environment variable.
 */
object CoreCardLibrary {

    val keytekiDataPath: String =
        System.getenv("KEYTEKI_DATA_PATH") ?: "${System.getProperty("user.home")}/work/keyteki/master-vault-data"

    /** Catalog of every supported set, shared by the library and by tests that audit card coverage. */
    val cards: List<CatalogCard> by lazy {
        val loader = JsonCardCatalogLoader(ObjectMapper(), keytekiDataPath)
        loader.loadSupportedSets()
    }

    /** Catalog cards the text audits read: the new MM cards that are not implemented yet are left out. */
    val auditedCards: List<CatalogCard> by lazy { cards.filter { it.id !in MmPending.ids } }

    private val catalog: Map<String, CatalogCard> by lazy {
        cards.associateBy { it.id }
    }

    fun create(targetChooser: TargetChooser = GreedyTargetChooser()): CardLibrary =
        buildCoreCardLibrary(catalog, targetChooser)
}

/**
 * New Mass Mutation cards still waiting for a script, a tag line and a review (`fidelity/mm-pending.txt`,
 * MM_PLAN.md). The list starts full and only shrinks; the coverage ratchet fails on an entry whose card is
 * already registered, so an implemented card cannot stay on it.
 */
object MmPending {
    val ids: Set<String> by lazy {
        val stream = MmPending::class.java.getResourceAsStream("/fidelity/mm-pending.txt")
            ?: error("missing resource /fidelity/mm-pending.txt")
        stream.bufferedReader().readLines().map { it.split("#")[0].trim() }.filter { it.isNotEmpty() }.toSet()
    }
}
