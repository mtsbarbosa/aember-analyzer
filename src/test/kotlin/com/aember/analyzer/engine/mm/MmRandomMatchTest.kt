package com.aember.analyzer.engine.mm

import com.aember.analyzer.domain.ai.RandomAI
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.AIPlayer
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.GameEngine
import com.aember.analyzer.domain.model.BonusIcon
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.DeckCard
import com.aember.analyzer.domain.model.Gigantic
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.domain.ports.CardCatalogPort
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.MmPending
import com.aember.analyzer.infrastructure.persistence.JsonCardCatalogLoader
import com.aember.analyzer.infrastructure.rest.MasterVaultDeckParser
import com.fasterxml.jackson.databind.ObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Full matches between random Mass Mutation decks: no card may crash or hang the engine. */
class MmRandomMatchTest {

    /** The printed MM set, reprints included, without the cards that still have no script. */
    private val pool: List<CatalogCard> = JsonCardCatalogLoader(ObjectMapper(), CoreCardLibrary.keytekiDataPath)
        .loadPack("MM.json")
        .filter { it.id !in MmPending.ids }

    /** The cards that are new in MM, to see every one of them often. */
    private val newCards: List<CatalogCard> = run {
        val earlier = JsonCardCatalogLoader(ObjectMapper(), CoreCardLibrary.keytekiDataPath).let { loader ->
            listOf("CotA.json", "AoA.json", "WC.json").flatMap { loader.loadPack(it) }.map { it.id }.toSet()
        }
        pool.filter { it.id !in earlier }
    }

    private fun deck(cards: List<CatalogCard>, seed: Long, enhanced: Boolean = true): Deck {
        val random = java.util.Random(seed)
        val byHouse = cards.groupBy { it.house }
        val houses = byHouse.keys.shuffled(random).take(3)
        val picked = houses.flatMap { house -> List(12) { byHouse.getValue(house)[random.nextInt(byHouse.getValue(house).size)] } }
        return Deck(
            uuid = "random-$seed",
            name = "Random $seed",
            expansion = 479,
            identity = "random-$seed",
            houses = houses,
            // one copy in three carries up to four bonus icons
            cards = picked.map { card ->
                card to if (!enhanced || random.nextInt(3) > 0) emptyList()
                else List(1 + random.nextInt(4)) { listOf("amber", "capture", "damage", "draw")[random.nextInt(4)] }
            }.groupBy { (card, icons) -> card.id to icons }.map { (key, copies) ->
                DeckCard(key.first, copies.size, copies.first().first.house, false, false, key.second, false)
            }
        )
    }

    private fun play(cards: List<CatalogCard>, matches: Int, ai: (CardLibrary) -> AIPlayer) {
        val library = CoreCardLibrary.create()
        val failures = mutableListOf<String>()
        repeat(matches) { seed ->
            val a = deck(cards, seed * 2L)
            val b = deck(cards, seed * 2L + 1)
            try {
                val game = GameEngine(library, ai(library), ai(library)).runMatch(a, b, seed.toLong())
                check(game.players.all { it.amber >= 0 }) { "negative amber" }
            } catch (e: Throwable) {
                failures += "seed $seed: ${e.javaClass.simpleName}: ${e.message} at " +
                    e.stackTrace.filter { it.className.startsWith("com.aember") }.take(4).joinToString(" < ")
            }
        }
        assertThat(failures.distinctBy { it.substringAfter(": ") }.take(12)).isEmpty()
    }

    @Test
    fun `an imported deck is played with its enhanced copies`() {
        val mapper = ObjectMapper()
        val catalog = JsonCardCatalogLoader(mapper, CoreCardLibrary.keytekiDataPath).loadSupportedSets()
        val port = object : CardCatalogPort {
            override fun loadAll() = catalog
            override fun findById(id: String) = catalog.firstOrNull { it.id == id }
            override fun loadByExpansion(expansion: Int) = catalog.filter { it.expansion == expansion }
        }
        val file = javaClass.getResourceAsStream("/decks/mm-deck.json")
        val deck = MasterVaultDeckParser.parse(mapper.readTree(file), port)
        val enhanced = deck.cards.filter { it.enhancements.isNotEmpty() }
        assertThat(enhanced).isNotEmpty()
        val library = CoreCardLibrary.create()
        val game = GameEngine(library, TacticalAI(library), TacticalAI(library)).runMatch(deck, deck, 1L)
        val player = game.players[0]
        val keys = player.library + player.hand + player.discard + player.archives + player.purged +
            player.cardsInPlay().map { it.key }
        assertThat(keys.filter { '#' in it })
            .hasSize(enhanced.filter { card -> card.enhancements.any { BonusIcon.ofWord(it) != null } }.sumOf { it.count })
    }

    /** Zones hold copy keys: writing every copy with a suffix must not change any game (MM_PLAN, the B1 gate). */
    @Test
    fun `a suffix on every copy key changes no game`() {
        val library = CoreCardLibrary.create()
        val differing = mutableListOf<String>()
        repeat(600) { seed ->
            val cards = if (seed % 2 == 0) newCards else pool
            val a = deck(cards, seed * 2L, enhanced = false)
            val b = deck(cards, seed * 2L + 1, enhanced = false)
            val logs = listOf(false, true).map { neutral ->
                val ai = TacticalAI(library)
                GameEngine(library, ai, ai, neutralCardKeys = neutral).runMatch(a, b, seed.toLong()).log.map { it.message }
            }
            val (plain, suffixed) = logs
            if (plain != suffixed) {
                val at = plain.indices.firstOrNull { plain[it] != suffixed.getOrNull(it) } ?: plain.size
                differing += "seed $seed line $at: ${plain.getOrNull(at)} | ${suffixed.getOrNull(at)}"
            }
        }
        assertThat(differing.take(12)).isEmpty()
    }

    @Test
    fun `random AI plays decks of new MM cards without crashing`() = play(newCards, 600) { RandomAI() }

    @Test
    fun `tactical AI plays decks of new MM cards without crashing`() = play(newCards, 200) { TacticalAI(it) }

    @Test
    fun `tactical AI plays MM decks with reprints without crashing`() = play(pool, 150) { TacticalAI(it) }

    /** Decks rich in gigantic halves: no crash, and no card is lost or doubled when halves join and separate. */
    @Test
    fun `gigantic creatures keep both their cards through whole matches`() {
        val library = CoreCardLibrary.create()
        val wrong = mutableListOf<String>()
        var composed = 0
        repeat(300) { seed ->
            val a = giganticDeck(seed * 2L)
            val b = giganticDeck(seed * 2L + 1)
            val ai: AIPlayer = if (seed % 3 == 0) RandomAI() else TacticalAI(library)
            val game = GameEngine(library, ai, ai).runMatch(a, b, seed.toLong())
            val held = game.players.flatMap { p ->
                p.library + p.hand + p.discard + p.archives + p.purged + p.cardsInPlay().flatMap { card ->
                    CardKey.parts(card.key) + card.upgrades.map { it.key } + card.beneathCardIds
                }
            }
            if (held.size != 72) wrong += "seed $seed: ${held.size} cards"
            composed += game.log.count { "plays Deusillus" in it.message || "plays deusillus" in it.message }
        }
        assertThat(wrong.take(12)).isEmpty()
        assertThat(composed).isPositive()
    }

    private fun giganticDeck(seed: Long): Deck {
        val random = java.util.Random(seed)
        val byId = pool.associateBy { it.id }
        val houses = listOf(House.SAURIAN, House.LOGOS, House.UNTAMED)
        val picked = listOf("deusillus", "niffle-kong", "ultra-gravitron").zip(houses).flatMap { (bottom, house) ->
            val others = newCards.filter { it.house == house && !Gigantic.isHalf(it.id) }
            val halves = listOf(byId.getValue(bottom), byId.getValue("${bottom}2"))
            (halves + halves + List(8) { others[random.nextInt(others.size)] }).map { it.copy(house = house) }
        }
        return Deck(
            uuid = "gigantic-$seed",
            name = "Gigantic $seed",
            expansion = 479,
            identity = "gigantic-$seed",
            houses = houses,
            cards = picked.groupBy { it.id }.map { (id, copies) ->
                DeckCard(id, copies.size, copies.first().house, false, false, emptyList(), false)
            }
        )
    }
}
