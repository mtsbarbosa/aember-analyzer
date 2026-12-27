package com.aember.analyzer.engine

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.AIPlayer
import com.aember.analyzer.domain.engine.GameEngine
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.ActionGenerator
import com.aember.analyzer.domain.engine.action.ChooseHouseAction
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.ports.CardCatalogPort
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.infrastructure.persistence.JsonCardCatalogLoader
import com.aember.analyzer.infrastructure.persistence.PositionCodec
import com.aember.analyzer.infrastructure.rest.MasterVaultDeckParser
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ObjectNode
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class PositionCodecTest {

    private val library = CoreCardLibrary.create()

    private val deck = run {
        val cards = JsonCardCatalogLoader(ObjectMapper(), "/home/mateus/work/keyteki/master-vault-data")
            .loadCoreSet().associateBy { it.id }
        val catalog = object : CardCatalogPort {
            override fun loadAll() = cards.values.toList()
            override fun loadByExpansion(expansion: Int) = cards.values.filter { it.expansion == expansion }
            override fun findById(id: String) = cards[id]
        }
        MasterVaultDeckParser.parse(ObjectMapper().readTree(javaClass.getResource("/decks/cota-deck.json")!!), catalog)
    }

    @Test
    fun `a stored state reads back whole and offers the same actions`() {
        val generator = ActionGenerator(library)
        var stored = 0
        val checking = object : AIPlayer {
            private val ai = TacticalAI(library, AISettings.DEFAULT)
            override fun choose(game: GameState, actions: List<Action>): Action {
                if (PositionCodec.canStore(game)) {
                    val state = PositionCodec.encode(game)
                    val back = PositionCodec.decode(state)
                    assertThat(PositionCodec.encode(back)).isEqualTo(state)
                    assertThat(generator.generate(back).map { it.toString() }).isEqualTo(actions.map { it.toString() })
                    stored++
                }
                return ai.choose(game, actions)
            }
        }

        (1L..3L).forEach { GameEngine(library, checking, checking).runMatch(deck, deck, it) }

        assertThat(stored).isGreaterThan(100)
    }

    /** Guards the rollouts: whatever a match keeps outside its stored state shows up here as a different ending. */
    @Test
    fun `a match resumed from a stored state ends like the one it was taken from`() {
        fun ai() = TacticalAI(library, AISettings.DEFAULT)
        fun ending(game: GameState) = listOf(game.winnerIndex, game.turn, game.players.map { p ->
            listOf(p.amber, p.keys, p.hand.toList(), p.library.toList(), p.discard.toList(), p.creatures.map { it.cardId to it.damage })
        })
        var compared = 0

        for (seed in 1L..4L) {
            for (at in listOf(3, 20, 41)) {
                var state: ObjectNode? = null
                var atHouseChoice = false
                var decisions = 0
                val spy = object : AIPlayer by ai() {
                    private val inner = ai()
                    override fun choose(game: GameState, actions: List<Action>): Action {
                        if (decisions++ == at && PositionCodec.canStore(game)) {
                            state = PositionCodec.encode(game)
                            atHouseChoice = actions.any { it is ChooseHouseAction }
                            game.rng = java.util.Random(seed)
                        }
                        return inner.choose(game, actions)
                    }
                }
                val played = GameEngine(library, spy, spy).runMatch(deck, deck, seed)
                val copy = PositionCodec.decode(state ?: continue).also { it.rng = java.util.Random(seed) }

                val resumed = GameEngine(library, ai(), ai()).resume(copy, atHouseChoice, seed + 1000)

                assertThat(ending(resumed)).describedAs("seed %s decision %s", seed, at).isEqualTo(ending(played))
                compared++
            }
        }

        assertThat(compared).isGreaterThan(6)
    }
}
