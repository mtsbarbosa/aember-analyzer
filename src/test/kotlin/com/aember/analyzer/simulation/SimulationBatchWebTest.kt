package com.aember.analyzer.simulation

import com.aember.analyzer.IntegrationTest
import com.aember.analyzer.application.SimulationService
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.DeckCard
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.ports.CardCatalogPort
import com.aember.analyzer.domain.ports.DeckRepository
import com.aember.analyzer.infrastructure.persistence.JpaCardCatalogAdapter
import com.aember.analyzer.infrastructure.persistence.JsonCardCatalogLoader
import com.aember.analyzer.infrastructure.persistence.repository.DeckJpaRepository
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.util.UUID

/**
 * `POST /api/simulate/batch` runs several matches in one HTTP call (the measuring tools' bulk path).
 * The contract that matters: batch results equal the single-match results of the same seeds, so a
 * tool can switch transports without changing what it measures.
 */
@AutoConfigureMockMvc
class SimulationBatchWebTest : IntegrationTest() {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var deckRepository: DeckRepository

    @Autowired
    private lateinit var catalog: CardCatalogPort

    @Autowired
    private lateinit var adapter: JpaCardCatalogAdapter

    @Autowired
    private lateinit var loader: JsonCardCatalogLoader

    @Autowired
    private lateinit var deckJpaRepository: DeckJpaRepository

    @BeforeEach
    fun seed() {
        deckJpaRepository.deleteAll()
        if (catalog.loadAll().isEmpty()) {
            adapter.seedHousesAndExpansion()
            adapter.seed(loader.loadCoreSet())
        }
    }

    @Test
    fun `POST batch returns one result per requested match, in order`() {
        val deckA = saveDeck(name = "Batch Deck A")
        val deckB = saveDeck(name = "Batch Deck B")

        val seeds = listOf(7L, 8L, 9L, 10L, 11L)
        val body = """
            {"matches": [
                ${seeds.joinToString(",") { seed -> batchMatch(deckA.uuid, deckB.uuid, seed) }}
            ]}
        """.trimIndent()

        mockMvc.post("/api/simulate/batch") {
            contentType = MediaType.APPLICATION_JSON
            content = body
        }.andExpect {
            status { isOk() }
            jsonPath("$.results.length()") { value(seeds.size) }
            seeds.indices.forEach { i ->
                jsonPath("$.results[$i].winnerIndex") { exists() }
                jsonPath("$.results[$i].rounds") { isNumber() }
                jsonPath("$.results[$i].endCause") { exists() }
                jsonPath("$.results[$i].statistics.length()") { value(2) }
                jsonPath("$.results[$i].statistics[0].reaps") { isNumber() }
            }
        }
    }

    @Test
    fun `batch results equal the single-match results of the same seeds`() {
        val deckA = saveDeck(name = "Batch Deck C")
        val deckB = saveDeck(name = "Batch Deck D")

        val seeds = listOf(1L, 2L, 3L)
        val body = """
            {"matches": [
                ${seeds.joinToString(",") { seed -> batchMatch(deckA.uuid, deckB.uuid, seed) }}
            ]}
        """.trimIndent()

        val batchResponse = mockMvc.post("/api/simulate/batch") {
            contentType = MediaType.APPLICATION_JSON
            content = body
        }.andExpect { status { isOk() } }.andReturn().response.contentAsString

        seeds.forEachIndexed { index, seed ->
            val single = mockMvc.get("/api/simulate/${deckA.uuid}/${deckB.uuid}?seed=$seed")
                .andExpect { status { isOk() } }.andReturn().response.contentAsString
            val batchWinner = jsonValue(batchResponse, "/results/$index/winnerIndex").asInt()
            val singleWinner = jsonValue(single, "/winnerIndex").asInt()
            val batchRounds = jsonValue(batchResponse, "/results/$index/rounds").asInt()
            val singleRounds = jsonValue(single, "/rounds").asInt()
            assert(batchWinner == singleWinner) {
                "seed $seed: batch winner $batchWinner != single $singleWinner"
            }
            assert(batchRounds == singleRounds) {
                "seed $seed: batch rounds $batchRounds != single $singleRounds"
            }
        }
    }

    @Test
    fun `batch is independent of the concurrency setting`() {
        val deckA = saveDeck(name = "Batch Deck E")
        val deckB = saveDeck(name = "Batch Deck F")

        val matches = (1L..40L).joinToString(",") { seed -> batchMatch(deckA.uuid, deckB.uuid, seed) }
        val run = { concurrency: Int ->
            mockMvc.post("/api/simulate/batch") {
                contentType = MediaType.APPLICATION_JSON
                content = """{"concurrency": $concurrency, "matches": [$matches]}"""
            }.andExpect { status { isOk() } }.andReturn().response.contentAsString
        }
        val serial = run(1)
        val parallel = run(4)

        (1L..40L).forEachIndexed { index, _ ->
            val a = jsonValue(serial, "/results/$index/winnerIndex").asInt()
            val b = jsonValue(parallel, "/results/$index/winnerIndex").asInt()
            assert(a == b) { "match $index: winner differs between concurrency 1 and 4" }
        }
    }

    @Test
    fun `batch accepts per-match AI overrides`() {
        val deckA = saveDeck(name = "Batch Deck G")
        val deckB = saveDeck(name = "Batch Deck H")

        val body = """
            {"matches": [
                ${batchMatch(deckA.uuid, deckB.uuid, 5, aiA = "greedy", aiB = "random")},
                ${batchMatch(deckA.uuid, deckB.uuid, 5, aiA = "tactical:gangKill=false", aiB = "tactical")}
            ]}
        """.trimIndent()

        mockMvc.post("/api/simulate/batch") {
            contentType = MediaType.APPLICATION_JSON
            content = body
        }.andExpect {
            status { isOk() }
            jsonPath("$.results.length()") { value(2) }
        }
    }

    @Test
    fun `empty batch is rejected`() {
        mockMvc.post("/api/simulate/batch") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"matches": []}"""
        }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `oversized batch is rejected`() {
        val deckA = saveDeck(name = "Batch Deck I")
        val deckB = saveDeck(name = "Batch Deck J")
        // Validation must fail before a single match runs, so oversized is cheap to test.
        val matches = (1L..(SimulationService.MAX_BATCH_MATCHES + 1L))
            .joinToString(",") { seed -> batchMatch(deckA.uuid, deckB.uuid, seed) }

        mockMvc.post("/api/simulate/batch") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"matches": [$matches]}"""
        }.andExpect { status { isBadRequest() } }
    }

    @Test
    fun `unknown deck is rejected`() {
        val deckA = saveDeck(name = "Batch Deck K")
        val body = batchRequest(batchMatch(deckA.uuid, UUID.randomUUID().toString(), 1))

        mockMvc.post("/api/simulate/batch") {
            contentType = MediaType.APPLICATION_JSON
            content = body
        }.andExpect { status { isBadRequest() } }
    }

    private fun batchMatch(
        deckA: String,
        deckB: String,
        seed: Long,
        aiA: String = "tactical",
        aiB: String = "tactical"
    ): String {
        val escapedA = aiA.replace("\"", "\\\"")
        val escapedB = aiB.replace("\"", "\\\"")
        return """{"deckA": "$deckA", "deckB": "$deckB", "seed": $seed, "aiA": "$escapedA", "aiB": "$escapedB"}"""
    }

    private fun batchRequest(vararg matches: String): String =
        """{"matches": [${matches.joinToString(",")}]}"""

    /** Reads a path from a JSON string with Jackson's JSON-pointer syntax ("/results/0/winnerIndex"). */
    private fun jsonValue(json: String, pointer: String): com.fasterxml.jackson.databind.JsonNode =
        com.fasterxml.jackson.databind.ObjectMapper().readTree(json).at(pointer)
            .also { require(!it.isMissingNode) { "missing $pointer in response" } }

    private fun saveDeck(
        uuid: String = UUID.randomUUID().toString(),
        name: String,
        houses: List<House> = listOf(House.DIS, House.SANCTUM, House.UNTAMED)
    ): Deck {
        val deck = Deck(
            uuid = uuid,
            name = name,
            expansion = 341,
            identity = name.lowercase().replace(" ", "-"),
            houses = houses,
            cards = listOf(
                DeckCard(cardId = "anger", count = 1, effectiveHouse = House.BROBNAR, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false),
                DeckCard(cardId = "bad-penny", count = 1, effectiveHouse = House.SHADOWS, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false),
                DeckCard(cardId = "nexus", count = 1, effectiveHouse = House.SHADOWS, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false),
                DeckCard(cardId = "tocsin", count = 1, effectiveHouse = House.DIS, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false),
                DeckCard(cardId = "dust-imp", count = 1, effectiveHouse = House.DIS, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false),
                DeckCard(cardId = "ember-imp", count = 1, effectiveHouse = House.DIS, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false),
                DeckCard(cardId = "doc-bookton", count = 1, effectiveHouse = House.LOGOS, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false),
                DeckCard(cardId = "bumpsy", count = 1, effectiveHouse = House.BROBNAR, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false),
                DeckCard(cardId = "valdr", count = 1, effectiveHouse = House.BROBNAR, maverick = false, anomaly = false, enhancements = emptyList(), isNonDeck = false)
            )
        )
        return deckRepository.save(deck)
    }
}
