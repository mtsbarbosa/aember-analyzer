package com.aember.analyzer.deck

import com.aember.analyzer.IntegrationTest
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.DeckCard
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.ports.CardCatalogPort
import com.aember.analyzer.domain.ports.DeckRepository
import com.aember.analyzer.infrastructure.persistence.JpaCardCatalogAdapter
import com.aember.analyzer.infrastructure.persistence.JsonCardCatalogLoader
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate

/**
 * A match shuffles the deck's card list with its seed, so the list has to come back from the database as it was
 * saved, or the same seed deals another game. Without an ORDER BY, Postgres returns rows where they sit on disk,
 * and an update moves a row to the end.
 */
class DeckLoadOrderTest : IntegrationTest() {

    @Autowired
    private lateinit var loader: JsonCardCatalogLoader

    @Autowired
    private lateinit var adapter: JpaCardCatalogAdapter

    @Autowired
    private lateinit var catalog: CardCatalogPort

    @Autowired
    private lateinit var decks: DeckRepository

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val uuid = "load-order-test"

    @BeforeEach
    fun seed() {
        if (catalog.loadAll().isEmpty()) {
            adapter.seedHousesAndExpansion()
            adapter.seed(loader.loadCoreSet())
        }
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM decks WHERE uuid = ?", uuid)
    }

    @Test
    fun `a deck keeps its card and house order when its rows move in the database`() {
        // Neither alphabetical nor in house-id order, so an index scan would not give it back by chance.
        val houses = listOf(House.SHADOWS, House.BROBNAR, House.DIS)
        val cards = listOf("urchin" to House.SHADOWS, "troll" to House.BROBNAR, "dust-imp" to House.DIS)
        val saved = decks.save(
            Deck(
                uuid = uuid,
                name = "Load order",
                expansion = 341,
                identity = uuid,
                houses = houses,
                cards = cards.map { (id, house) -> DeckCard(id, 1, house, maverick = false, anomaly = false, emptyList(), isNonDeck = false) }
            )
        )

        for (table in listOf("deck_cards", "deck_houses")) {
            jdbc.update(
                "UPDATE $table SET house_id = house_id WHERE id = (SELECT min(id) FROM $table WHERE deck_id = ?)",
                saved.id
            )
        }

        val loaded = decks.findByUuid(uuid)!!
        assertThat(loaded.cards.map { it.cardId }).containsExactlyElementsOf(cards.map { it.first })
        assertThat(loaded.houses).containsExactlyElementsOf(houses)
    }
}
