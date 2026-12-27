package com.aember.analyzer.application

import com.aember.analyzer.domain.engine.fidelity.FidelityReport
import com.aember.analyzer.domain.engine.model.EndCause
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.MatchStatistics

data class SimulationOutcome(
    val gameState: GameState,
    val fidelity: FidelityReport,
    val belowFidelityThreshold: Boolean
)

/** One finished match of a batch; the REST layer maps it to its DTO. */
data class BatchMatchOutcome(
    val winnerIndex: Int?,
    val rounds: Int,
    val endCause: EndCause?,
    val statistics: List<MatchStatistics>
)

/** One requested match of a batch. */
data class BatchMatchRequest(
    val deckA: String,
    val deckB: String,
    val seed: Long,
    val aiA: String = "tactical",
    val aiB: String = "tactical"
)
