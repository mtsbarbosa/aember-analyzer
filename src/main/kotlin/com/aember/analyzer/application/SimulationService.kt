package com.aember.analyzer.application

import com.aember.analyzer.application.BatchMatchRequest
import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.GreedyAI
import com.aember.analyzer.domain.ai.TacticalAI
import com.aember.analyzer.domain.engine.AIPlayer
import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.GameEngine
import com.aember.analyzer.domain.engine.fidelity.FidelityReportService
import com.aember.analyzer.domain.ai.RandomAI
import org.slf4j.LoggerFactory
import com.aember.analyzer.domain.model.Deck
import com.aember.analyzer.domain.ports.DeckRepository
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

@Service
class SimulationService(
    private val deckRepository: DeckRepository,
    private val cardLibrary: CardLibrary,
    @Value("\${aember.simulation.fidelity-threshold:50.0}") private val fidelityThreshold: Double
) {

    private val logger = LoggerFactory.getLogger(SimulationService::class.java)

    // Memoized: each A/B or probe match is its own request, and an imported deck never changes.
    // A missing deck throws inside the lambda, which stores nothing, so a later import is picked up.
    private val decks = ConcurrentHashMap<String, Deck>()

    // Loaded outside computeIfAbsent: that holds a monitor, which pins a virtual thread through the database call and
    // can leave every carrier waiting until the connection pool times out.
    private fun deck(uuid: String): Deck = decks[uuid] ?: run {
        val loaded = deckRepository.findByUuid(uuid) ?: throw IllegalArgumentException("Deck not found: $uuid")
        decks.putIfAbsent(uuid, loaded) ?: loaded
    }

    fun simulate(
        deckUuidA: String,
        deckUuidB: String,
        seed: Long,
        aiA: String = "tactical",
        aiB: String = "tactical"
    ): SimulationOutcome {
        return simulate(deck(deckUuidA), deck(deckUuidB), seed, aiA, aiB)
    }

    fun simulate(
        deckA: Deck,
        deckB: Deck,
        seed: Long,
        aiA: String = "tactical",
        aiB: String = "tactical"
    ): SimulationOutcome {
        val playerA = createAI(aiA)
        val playerB = createAI(aiB)
        val engine = GameEngine(cardLibrary, playerA, playerB)
        val gameState = engine.runMatch(deckA, deckB, seed)
        val fidelityReport = FidelityReportService.report(gameState)
        val belowThreshold = !FidelityReportService.passesThreshold(fidelityReport, fidelityThreshold)

        if (belowThreshold) {
            logger.warn(
                "Match fidelity {}% is below threshold {}%. Lowest cards: {}",
                String.format("%.1f", fidelityReport.score),
                fidelityThreshold,
                fidelityReport.lowestCards.map { "${it.first}=${it.second}" }
            )
        }

        return SimulationOutcome(gameState, fidelityReport, belowThreshold)
    }

    companion object {
        /** Matches per batch request; bounds the synchronous HTTP response. */
        const val MAX_BATCH_MATCHES = 2000
    }

    /**
     * Runs the given matches in parallel and returns their summaries in order.
     *
     * The measuring tools (ai-ab, probes) drive thousands of matches; per-match HTTP costs more than the
     * match itself. One batch call runs a whole chunk on the in-process executor, which is both faster and
     * deterministic: the same seed and AI specs give the same result through `/api/simulate` or a batch.
     * A failed match fails the whole batch: the tools index results by position, so a hole would silently
     * corrupt a pairing.
     */
    fun simulateBatch(
        matches: List<BatchMatchRequest>,
        concurrency: Int? = null
    ): List<BatchMatchOutcome> {
        if (matches.isEmpty()) throw IllegalArgumentException("matches must not be empty")
        if (matches.size > MAX_BATCH_MATCHES) {
            throw IllegalArgumentException("matches must not exceed $MAX_BATCH_MATCHES per request")
        }
        val decksByUuid = ConcurrentHashMap<String, Deck>()
        matches.forEach {
            decksByUuid.computeIfAbsent(it.deckA) { uuid -> deck(uuid) }
            decksByUuid.computeIfAbsent(it.deckB) { uuid -> deck(uuid) }
        }
        val executor = Executors.newFixedThreadPool(
            (concurrency ?: Runtime.getRuntime().availableProcessors()).coerceAtLeast(1),
            Thread.ofVirtual().name("batch-sim-", 0).factory()
        )
        try {
            return matches.map { match ->
                executor.submit(Callable {
                    val outcome = simulate(
                        decksByUuid.getValue(match.deckA),
                        decksByUuid.getValue(match.deckB),
                        match.seed,
                        match.aiA,
                        match.aiB
                    )
                    val state = outcome.gameState
                    BatchMatchOutcome(
                        winnerIndex = state.winnerIndex,
                        rounds = state.round,
                        endCause = state.endCause,
                        statistics = state.players.map { it.statistics }
                    )
                })
            }.map { it.get() }
        } catch (e: ExecutionException) {
            throw IllegalArgumentException("Match failed: ${e.cause?.message ?: e.message}")
        } finally {
            executor.shutdown()
        }
    }

    private fun createAI(type: String): AIPlayer {
        // "tactical:burstHold=true,..." = default tactical profile with setting overrides (A/B experiments)
        if (type.startsWith("tactical:", ignoreCase = true)) {
            return TacticalAI(cardLibrary, AISettings.DEFAULT.withOverrides(type.substringAfter(':')))
        }
        return when (type.lowercase()) {
            "greedy" -> GreedyAI()
            "random" -> RandomAI()
            "tactical" -> TacticalAI(cardLibrary, AISettings.DEFAULT)
            "aggressive" -> TacticalAI(cardLibrary, AISettings.AGGRESSIVE)
            "economic" -> TacticalAI(cardLibrary, AISettings.ECONOMIC)
            else -> {
                logger.warn("Unknown AI type '{}', defaulting to tactical", type)
                TacticalAI(cardLibrary, AISettings.DEFAULT)
            }
        }
    }
}
