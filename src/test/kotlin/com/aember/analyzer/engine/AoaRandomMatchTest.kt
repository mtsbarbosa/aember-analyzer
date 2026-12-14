package com.aember.analyzer.engine

import com.aember.analyzer.domain.ai.RandomAI
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.AIPlayer
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.GameEngine
import com.aember.analyzer.domain.model.CatalogCard
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.model.DeckCard
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.infrastructure.persistence.JsonCardCatalogLoader
import com.fasterxml.jackson.databind.ObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Full matches between random Age of Ascension decks: no card may crash or hang the engine. */
class AoaRandomMatchTest {

    /** The printed AoA set, reprints included (they keep expansion 341 in the merged catalog). */
    private val pool: List<CatalogCard> = JsonCardCatalogLoader(ObjectMapper(), CoreCardLibrary.keytekiDataPath)
        .loadPack("AoA.json")

    private fun deck(cards: List<CatalogCard>, seed: Long): Deck {
        val random = java.util.Random(seed)
        val byHouse = cards.groupBy { it.house }
        val houses = byHouse.keys.shuffled(random).take(3)
        val picked = houses.flatMap { house -> List(12) { byHouse.getValue(house)[random.nextInt(byHouse.getValue(house).size)] } }
        return Deck(
            uuid = "random-$seed",
            name = "Random $seed",
            expansion = 435,
            identity = "random-$seed",
            houses = houses,
            cards = picked.groupBy { it.id }.map { (id, copies) ->
                DeckCard(id, copies.size, copies.first().house, false, false, emptyList(), false)
            }
        )
    }

    private fun play(matches: Int, ai: (CardLibrary) -> AIPlayer) {
        val library = CoreCardLibrary.create()
        val failures = mutableListOf<String>()
        repeat(matches) { seed ->
            val a = deck(pool, seed * 2L)
            val b = deck(pool, seed * 2L + 1)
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
    fun `random AI plays AoA decks without crashing`() = play(600) { RandomAI() }

    @Test
    fun `tactical AI plays AoA decks without crashing`() = play(150) { TacticalAI(it) }
}
