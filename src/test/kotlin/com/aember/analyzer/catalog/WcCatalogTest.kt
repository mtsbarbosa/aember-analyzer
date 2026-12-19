package com.aember.analyzer.catalog

import com.aember.analyzer.IntegrationTest
import com.aember.analyzer.domain.model.CardSlug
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

class WcCatalogTest : IntegrationTest() {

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

    @Test
    fun `house names parse however they are spelled`() {
        for (spelling in listOf("staralliance", "Star Alliance", "StarAlliance", "STAR_ALLIANCE", "star_alliance")) {
            assertThat(House.parse(spelling)).isEqualTo(House.STAR_ALLIANCE)
        }
        assertThat(House.parse("Saurian")).isEqualTo(House.SAURIAN)
        assertThat(House.parse("shadows")).isEqualTo(House.SHADOWS)
        assertThat(House.parseOrNull("nonsense")).isNull()
    }

    @Test
    fun `WC adds its new cards and its anomalies and leaves reprints where they were`() {
        // 415 ids in WC.json: 121 reprints of Core and AoA stay in their sets, 10 anomalies are expansion 453.
        assertThat(catalog.loadByExpansion(341)).hasSize(370)
        assertThat(catalog.loadByExpansion(435)).hasSize(204)
        assertThat(catalog.loadByExpansion(452)).hasSize(284)
        assertThat(catalog.loadByExpansion(453)).hasSize(10)
        assertThat(catalog.findById("anger")!!.expansion).isEqualTo(341)
        assertThat(catalog.findById("nerve-blast")!!.expansion).isNotEqualTo(452)
        assertThat(catalog.loadByExpansion(452).map { it.house }.toSet()).containsExactlyInAnyOrder(
            House.BROBNAR, House.DIS, House.LOGOS, House.SHADOWS, House.UNTAMED, House.SAURIAN, House.STAR_ALLIANCE
        )
    }

    @Test
    fun `every card of the pack resolves in the catalog`() {
        val ids = loader.loadPack("WC.json").map { it.id }
        assertThat(ids).hasSize(415).doesNotHaveDuplicates()
        assertThat(ids.filter { catalog.findById(it) == null }).isEmpty()
    }

    @Test
    fun `seeding again adds nothing`() {
        assertThat(adapter.seedMissing(loader.loadSupportedSets())).isZero()
    }

    @Test
    fun `the anomaly expansion has no pack of its own`() {
        val expansions = loader.loadExpansions().associateBy { it.id }
        assertThat(expansions.getValue(452).pack).isEqualTo("WC.json")
        assertThat(expansions.getValue(453).pack).isNull()
    }

    @Test
    fun `WC amber is written like Core`() {
        val texts = loader.loadPack("WC.json").filter { it.expansion != 341 }.associate { it.id to it.text }
        val bare = Regex("""(?<![<\w])(\d+ ?)?[AD](?![\w>])""")
        val article = Regex("""(^|[.:“] )A """)
        assertThat(texts.filterValues { bare.containsMatchIn(it.replace(article, "$1a ")) }).isEmpty()
        assertThat(texts.getValue("primus-unguis")).contains("for each <A> on Primus Unguis")
        assertThat(texts.getValue("the-quiet-anvil")).startsWith("Keys cost –2<A>.")
        assertThat(texts.getValue("imperial-forge")).contains("+8<A> current cost").contains("1<A> for each <A> on friendly")
        assertThat(texts.getValue("draining-touch")).contains("no <A> on it")
        assertThat(texts.values).noneMatch { it.contains('\r') }
    }

    @Test
    fun `cards with an ae or an o umlaut keep the id the importer expects`() {
        // sanitizeId drops the letters, as it already does for Æmber Imp and Irradiated Æmber.
        for (id in listOf("skll", "cndle-unit", "mbertracker")) assertThat(catalog.findById(id)).`as`(id).isNotNull
    }

    private fun parse(expansion: Int, houses: List<String>, titles: List<Pair<String, String>>): Deck {
        val cards = titles.mapIndexed { i, (title, house) -> """{"id":"c$i","card_title":"$title","house":"$house"}""" }
        return MasterVaultDeckParser.parse(
            ObjectMapper().readTree(
                """{"data":{"id":"d","name":"n","expansion":$expansion,"_links":{"houses":[${houses.joinToString(",") { "\"$it\"" }}],
                   "cards":[${titles.indices.joinToString(",") { "\"c$it\"" }}]}},"_linked":{"cards":[${cards.joinToString(",")}]}}"""
            ),
            catalog
        )
    }

    @Test
    fun `a Master Vault deck with Star Alliance parses and round trips through the houses table`() {
        val deck = parse(
            452, listOf("staralliance", "brobnar", "logos"),
            listOf("Sköll" to "brobnar", "C.Æ.N.D.L.E. Unit" to "logos", "Æmbertracker" to "staralliance")
        )
        assertThat(deck.houses).containsExactly(House.STAR_ALLIANCE, House.BROBNAR, House.LOGOS)
        assertThat(deck.cards.map { it.cardId }).containsExactlyInAnyOrder("skll", "cndle-unit", "mbertracker")
        assertThat(CardSlug.fromTitle("Sköll")).isNotEqualTo("skll") // the title slugs differently: the name lookup finds it
        assertThat(deck.cards.first { it.cardId == "mbertracker" }.effectiveHouse).isEqualTo(House.STAR_ALLIANCE)

        val uuid = UUID.randomUUID().toString()
        deckRepository.save(deck.copy(uuid = uuid))
        val loaded = deckRepository.findByUuid(uuid)!!
        assertThat(loaded.houses).containsExactly(House.STAR_ALLIANCE, House.BROBNAR, House.LOGOS)
        assertThat(loaded.expansion).isEqualTo(452)
        assertThat(loaded.cards.map { it.effectiveHouse }).contains(House.STAR_ALLIANCE)
    }

    @Test
    fun `a deck stays in expansion 452 when it holds an anomaly`() {
        val anomaly = loader.loadPack("WC.json").first { it.expansion == 453 }
        val deck = parse(452, listOf("logos"), listOf(anomaly.name to "logos"))
        assertThat(deck.expansion).isEqualTo(452)
        assertThat(deck.cards.single().cardId).isEqualTo(anomaly.id)
    }
}
