package com.aember.analyzer.infrastructure.config

import com.aember.analyzer.infrastructure.persistence.JsonCardCatalogLoader
import com.aember.analyzer.infrastructure.persistence.JpaCardCatalogAdapter
import org.slf4j.LoggerFactory
import org.springframework.context.annotation.Profile
import org.springframework.stereotype.Component

/**
 * Brings the card catalog up to date with keyteki: supported sets and cards that are not stored yet are
 * inserted. [CardLibraryConfig] calls this before reading the catalog.
 */
@Component
@Profile("!test")
class CatalogSeeder(
    private val loader: JsonCardCatalogLoader,
    private val adapter: JpaCardCatalogAdapter
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    fun seed() {
        adapter.seedHousesAndExpansion()
        adapter.seedExpansions(loader.loadExpansions())
        val added = adapter.seedMissing(loader.loadSupportedSets())
        logger.info("Card catalog up to date; added $added cards")
    }
}
