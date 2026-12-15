package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.model.CardTag
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.engine.model.InPlayCard

/** Lost in the Woods: which creatures are best shuffled away. */
class ShuffleValuation(private val context: AiContext) {
    private val library = context.library
    private val traits = context.traits
    private val picks = context.settings.picks

    /** What shuffling one of our creatures away costs (a great Play: effect counts for shuffling it). */
    fun keepOwn(c: InPlayCard): Double =
        context.creatureValue.creatureWorth(c) + 0.3 + c.capturedAmber * 0.5 - replayDiscount(c.cardId)

    /** What shuffling an enemy creature away is worth to us: its worth and captured amber, minus a harmful replay. */
    fun enemyScore(c: InPlayCard): Double {
        val harmful = library.cardData(c.cardId)?.tags?.contains(CardTag.HARMFUL_PLAY) == true
        val harm = if (harmful) picks.shuffleEnemyPlayHarm else 0.0
        return context.creatureValue.creatureWorth(c) + 0.5 + c.capturedAmber * 0.5 - harm
    }

    /** [keepOwn] for a creature still in hand, which could be played first to become fodder. */
    fun keepOwnInHand(id: String): Double {
        val card = library.cardData(id) ?: return 0.0
        var worth = (card.power ?: 0) * 0.1 + 0.3
        if (CardTag.SKIRMISH_TEXT in card.tags) worth += 1.0
        if (CardTag.HAZARDOUS_TEXT in card.tags) worth += 1.0
        if (CardTag.ELUSIVE_TEXT in card.tags) worth += 0.5
        if (CardTag.TAUNT_TEXT in card.tags) worth += 0.5
        if (CardTag.ASSAULT_TEXT in card.tags) worth += 0.5
        return worth - replayDiscount(id)
    }

    private fun replayDiscount(cardId: String) = if (traits.hasPlayEffect(cardId)) picks.shuffleReplayValue else 0.0
}
