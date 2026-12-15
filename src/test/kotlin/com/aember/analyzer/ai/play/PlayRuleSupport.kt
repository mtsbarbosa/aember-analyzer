package com.aember.analyzer.ai.play

import com.aember.analyzer.ai.valuation.library
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.play.PlayContext
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.engine.support.Scenario

/** What a play rule sees when the active player weighs [cardId]. */
internal fun Scenario.weighing(context: AiContext, cardId: String) =
    PlayContext(context, game, PlayCardAction(cardId), library.cardData(cardId)!!, 1.0)
