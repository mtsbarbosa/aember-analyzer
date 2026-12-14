package com.aember.analyzer.domain.ai.tactical

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.AiKnowledge
import com.aember.analyzer.domain.ai.SituationalValuation
import com.aember.analyzer.domain.engine.CardLibrary

/** What every part of the tactical AI reads: cards, settings and tags. None of it changes during a match. */
class AiContext(
    val library: CardLibrary,
    val settings: AISettings,
    val knowledge: AiKnowledge = AiKnowledge.bundled
) {
    val situational = SituationalValuation(library, settings, knowledge)
    val traits = CardTraits(library)
}

internal fun format(value: Double): String = String.format("%.2f", value)
