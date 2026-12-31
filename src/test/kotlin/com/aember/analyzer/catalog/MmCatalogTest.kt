package com.aember.analyzer.catalog

import com.aember.analyzer.IntegrationTest
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.DeckCard
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.ports.CardCatalogPort
import com.aember.analyzer.domain.ports.DeckRepository
import com.aember.analyzer.infrastructure.persistence.JpaCardCatalogAdapter
import com.aember.analyzer.infrastructure.persistence.JsonCardCatalogLoader
import com.aember.analyzer.infrastructure.rest.MasterVaultDeckParser
import com.fasterxml.jackson.databind.ObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID

class MmCatalogTest : IntegrationTest() {

    @Autowired
    private lateinit var loader: JsonCardCatalogLoader

    @Autowired
    private lateinit var adapter: JpaCardCatalogAdapter

    @Autowired
    private lateinit var catalog: CardCatalogPort

    @Autowired
    private lateinit var deckRepository: DeckRepository

    @BeforeEach
    fun seed() {
        adapter.seedHousesAndExpansion()
        adapter.seedExpansions(loader.loadExpansions())
        adapter.seedMissing(loader.loadSupportedSets())
    }

    /** keyteki's own Mass Mutation fixture: enhanced, gigantic, It's Coming, a legacy card, a non-ASCII name. */
    private fun fixture(): Deck = MasterVaultDeckParser.parse(
        ObjectMapper().readTree(javaClass.getResourceAsStream("/decks/mm-deck.json")), catalog
    )

    private fun Deck.rows(cardId: String) = cards.filter { it.cardId == cardId }

    @Test
    fun `MM adds its new cards and leaves reprints where they were`() {
        // 425 ids in MM.json: 164 reprints of Core, AoA and WC stay in their sets.
        assertThat(catalog.loadByExpansion(479)).hasSize(261)
        assertThat(catalog.loadByExpansion(341)).hasSize(370)
        assertThat(catalog.loadByExpansion(435)).hasSize(204)
        assertThat(catalog.loadByExpansion(452)).hasSize(284)
        assertThat(catalog.loadByExpansion(453)).hasSize(10)
        assertThat(catalog.loadByExpansion(479).map { it.house }.toSet()).containsExactlyInAnyOrder(
            House.DIS, House.LOGOS, House.SANCTUM, House.SHADOWS, House.UNTAMED, House.SAURIAN, House.STAR_ALLIANCE
        )
    }

    @Test
    fun `every card of the pack resolves in the catalog`() {
        val ids = loader.loadPack("MM.json").map { it.id }.distinct()
        assertThat(ids).hasSize(425)
        assertThat(ids.filter { catalog.findById(it) == null }).isEmpty()
    }

    @Test
    fun `seeding again adds nothing`() {
        assertThat(adapter.seedMissing(loader.loadSupportedSets())).isZero()
    }

    @Test
    fun `MM text is written like Core and keeps the enhancement letters`() {
        val texts = loader.loadPack("MM.json").associate { it.id to it.text }
        assertThat(texts.values).noneMatch { text -> text.any { it == '\r' || it == '\n' || it == '\uFEFF' } }
        assertThat(texts.getValue("infomorph")).startsWith("Enhance RR.")
        assertThat(texts.getValue("amphora-captura")).startsWith("Enhance AADDRR.")
        assertThat(texts.getValue("mutagenesis-researcher")).startsWith("Enhance APTDR.")
        assertThat(texts.getValue("dark-minion")).startsWith("Enhance D.").contains("Deal 1<D> to each enemy creature")
        assertThat(texts.getValue("mindfire")).contains("Steal 1<A> for each bonus icon")
        assertThat(texts.values).noneMatch { Regex("""Enhance \S*<""").containsMatchIn(it) }
    }

    @Test
    fun `the fixture deck parses as keyteki parses it`() {
        val deck = fixture()

        assertThat(deck.expansion).isEqualTo(479)
        assertThat(deck.houses).containsExactlyInAnyOrder(House.DIS, House.LOGOS, House.UNTAMED)
        assertThat(deck.cards.sumOf { it.count }).isEqualTo(36) // both halves of the gigantic creature count
        assertThat(deck.cards.map { it.cardId }).contains("it-s-coming", "etan-s-jar", "mberspine-mongrel", "the-evil-eye")

        // The two halves of the gigantic creature share a title; the art half gets keyteki's suffix.
        assertThat(deck.rows("ultra-gravitron").single().enhancements).isEmpty()
        assertThat(deck.rows("ultra-gravitron2").single().enhancements).containsExactly("capture", "draw")

        assertThat(deck.rows("umbra-fiend").single().enhancements).containsExactly("damage", "draw")
        // Three Infomorphs: two plain, one enhanced.
        assertThat(deck.rows("infomorph").map { it.count to it.enhancements })
            .containsExactlyInAnyOrder(2 to emptyList(), 1 to listOf("draw"))
    }

    @Test
    fun `copies of one card with different icons keep their own`() {
        val icons = listOf(listOf("amber"), listOf("damage", "damage"), listOf("amber"))
        val entries = icons.joinToString(",") { list ->
            """{"card_id":"c","bonus_icons":[${list.joinToString(",") { "\"$it\"" }}]}"""
        }
        val deck = MasterVaultDeckParser.parse(
            ObjectMapper().readTree(
                """{"data":{"id":"d","name":"n","expansion":479,"bonus_icons":[$entries],
                   "_links":{"houses":["Dis"],"cards":["c","c","c","c"]}},
                   "_linked":{"cards":[{"id":"c","card_title":"Dark Minion","house":"Dis"}]}}"""
            ),
            catalog
        )

        // The fourth copy has no entry, so no icons.
        assertThat(deck.cards.map { it.count to it.enhancements }).containsExactlyInAnyOrder(
            2 to listOf("amber"), 1 to listOf("damage", "damage"), 1 to emptyList()
        )
    }

    @Test
    fun `a card printed in several houses belongs to the house Master Vault sends`() {
        val deck = MasterVaultDeckParser.parse(
            ObjectMapper().readTree(
                """{"data":{"id":"d","name":"n","expansion":479,"_links":{"houses":["Sanctum"],"cards":["c"]}},
                   "_linked":{"cards":[{"id":"c","card_title":"Orb of Wonder","house":"Sanctum"}]}}"""
            ),
            catalog
        )

        assertThat(deck.cards.single().effectiveHouse).isEqualTo(House.SANCTUM)
        val data = catalog.findById("orb-of-wonder")!!
        assertThat(data.house).isEqualTo(House.BROBNAR)
        assertThat(CardLibrary(mapOf(data.id to data)).cardData(data.id, deck)!!.house).isEqualTo(House.SANCTUM)
    }

    @Test
    fun `a maverick copy decides the house over an ordinary copy`() {
        val data = catalog.findById("urchin")!!
        fun row(house: House, maverick: Boolean) =
            DeckCard(data.id, 1, house, maverick, anomaly = false, enhancements = emptyList(), isNonDeck = false)
        val deck = Deck(
            uuid = "d", name = "n", expansion = 479, identity = "n", houses = emptyList(),
            cards = listOf(row(House.SHADOWS, false), row(House.DIS, true))
        )

        assertThat(CardLibrary(mapOf(data.id to data)).cardData(data.id, deck)!!.house).isEqualTo(House.DIS)
    }

    @Test
    fun `an enhanced deck round trips through the database`() {
        val uuid = UUID.randomUUID().toString()
        deckRepository.save(fixture().copy(uuid = uuid))
        val loaded = deckRepository.findByUuid(uuid)!!

        assertThat(loaded.expansion).isEqualTo(479)
        assertThat(loaded.rows("ultra-gravitron2").single().enhancements).containsExactly("capture", "draw")
        assertThat(loaded.rows("infomorph").sumOf { it.count }).isEqualTo(3)
    }
}
