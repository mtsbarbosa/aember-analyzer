package com.aember.analyzer.catalog

import com.aember.analyzer.IntegrationTest
import com.aember.analyzer.domain.ports.CardCatalogPort
import com.aember.analyzer.infrastructure.persistence.JpaCardCatalogAdapter
import com.aember.analyzer.infrastructure.persistence.JsonCardCatalogLoader
import com.aember.analyzer.infrastructure.rest.MasterVaultDeckParser
import com.fasterxml.jackson.databind.ObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired

class AoaCatalogTest : IntegrationTest() {

    @Autowired
    private lateinit var loader: JsonCardCatalogLoader

    @Autowired
    private lateinit var adapter: JpaCardCatalogAdapter

    @Autowired
    private lateinit var catalog: CardCatalogPort

    @BeforeEach
    fun seed() {
        adapter.seedHousesAndExpansion()
        adapter.seedExpansions(loader.loadExpansions())
        adapter.seedMissing(loader.loadSupportedSets())
    }

    @Test
    fun `AoA adds its new cards and leaves reprints in Core`() {
        assertThat(catalog.loadByExpansion(341)).hasSize(370)
        assertThat(catalog.loadByExpansion(435)).hasSize(204)
        assertThat(catalog.findById("anger")!!.expansion).isEqualTo(341)
    }

    @Test
    fun `seeding again adds nothing`() {
        assertThat(adapter.seedMissing(loader.loadSupportedSets())).isZero()
    }

    @Test
    fun `AoA amber and damage are written like Core`() {
        val texts = loader.loadPack("AoA.json").associate { it.id to it.text }
        val bare = Regex("""(?<![<\w])(\d+ ?)?[AD](?![\w>])""")
        // The article "A" opens a sentence or a quoted ability.
        val article = Regex("""(^|[.:“] )A """)
        assertThat(texts.filterValues { bare.containsMatchIn(it.replace(article, "$1a ")) }).isEmpty()
        assertThat(texts.getValue("nerve-blast")).contains("Steal 1<A>").contains("deal 2<D>")
        assertThat(texts.getValue("the-vaultkeeper")).contains("Your <A> cannot be stolen")
        assertThat(texts.values).noneMatch { it.contains('\r') }
    }

    @Test
    fun `a deck title that slugs differently from its id resolves by name`() {
        val names = listOf("Z.Y.X. Researcher", "Director of Z.Y.X.", "Project Z.Y.X.", "Nature’s Call")
        val cards = names.mapIndexed { i, name -> """{"id":"c$i","card_title":"$name","house":"Logos"}""" }
        val deck = MasterVaultDeckParser.parse(
            ObjectMapper().readTree(
                """{"data":{"id":"d","name":"n","expansion":435,"_links":{"houses":["Logos"],
                   "cards":["c0","c1","c2","c3"]}},"_linked":{"cards":[${cards.joinToString(",")}]}}"""
            ),
            catalog
        )
        assertThat(deck.cards.map { it.cardId })
            .containsExactly("zyx-researcher", "director-of-zyx", "project-zyx", "nature-s-call")
    }
}
