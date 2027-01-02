package com.aember.analyzer.ai.play

import com.aember.analyzer.ai.valuation.context
import com.aember.analyzer.ai.valuation.library
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.play.Adjustment
import com.aember.analyzer.domain.ai.tactical.play.PlayContext
import com.aember.analyzer.domain.ai.tactical.play.PlayRule
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.engine.support.Scenario

/** What a play rule sees when the active player weighs [cardId]. */
internal fun Scenario.weighing(context: AiContext, cardId: String) =
    PlayContext(context, game, PlayCardAction(cardId), library.cardData(cardId)!!, 1.0)

/** What [rule] says about playing [cardId] here, on [targetId] for an upgrade; null when it does not apply. */
internal fun Scenario.judge(rule: PlayRule, cardId: String, overrides: String = "", targetId: String? = null): Adjustment? {
    val action = PlayCardAction(cardId, targetCreatureId = targetId)
    return rule.evaluate(PlayContext(context(overrides), game, action, library.cardData(cardId)!!, 1.0))
}
