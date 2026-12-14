package com.aember.analyzer.domain.ai.tactical

import com.aember.analyzer.domain.engine.action.Action

/** A legal action, what the AI thinks of it and why (the text that goes to the game log). */
data class ScoredAction(
    val action: Action,
    val score: Double,
    val rationale: String
)
