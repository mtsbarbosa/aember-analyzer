package com.aember.analyzer.adapter.rest

import com.aember.analyzer.application.BatchMatchRequest
import com.aember.analyzer.application.SimulationService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/simulate")
class SimulationController(
    private val simulationService: SimulationService
) {

    @GetMapping("/{deckA}/{deckB}")
    fun simulate(
        @PathVariable deckA: String,
        @PathVariable deckB: String,
        @RequestParam seed: Long? = null,
        @RequestParam aiA: String? = null,
        @RequestParam aiB: String? = null,
        @RequestHeader("X-Debug", required = false, defaultValue = "false") debug: Boolean
    ): ResponseEntity<SimulationResponse> {
        val outcome = simulationService.simulate(
            deckA,
            deckB,
            seed ?: System.currentTimeMillis(),
            aiA = aiA ?: "tactical",
            aiB = aiB ?: "tactical"
        )
        val response: SimulationResponse = if (debug) {
            SimulationResultDto(
                gameState = outcome.gameState,
                fidelity = outcome.fidelity,
                belowFidelityThreshold = outcome.belowFidelityThreshold
            )
        } else {
            outcome.toSummary()
        }
        return ResponseEntity.ok(response)
    }

    /**
     * Runs a list of matches in one call and returns their summaries in order.
     * The measuring tools drive thousands of matches; per-match HTTP costs more than the
     * match itself, so a tool sends a chunk here instead. Validation errors (empty or
     * oversized batches, unknown decks) return 400 via RestExceptionHandler.
     */
    @PostMapping("/batch")
    fun simulateBatch(
        @org.springframework.web.bind.annotation.RequestBody body: BatchSimulateRequest
    ): ResponseEntity<BatchSimulateResponseDto> {
        val results = simulationService.simulateBatch(
            body.matches.map {
                BatchMatchRequest(
                    deckA = it.deckA,
                    deckB = it.deckB,
                    seed = it.seed,
                    aiA = it.aiA,
                    aiB = it.aiB
                )
            },
            body.concurrency
        )
        return ResponseEntity.ok(
            BatchSimulateResponseDto(
                results.map {
                    BatchMatchResultDto(
                        winnerIndex = it.winnerIndex,
                        rounds = it.rounds,
                        endCause = it.endCause,
                        statistics = it.statistics.map { stats -> stats.toDto() }
                    )
                }
            )
        )
    }
}
