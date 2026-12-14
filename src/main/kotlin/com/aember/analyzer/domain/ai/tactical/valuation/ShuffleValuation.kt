package com.aember.analyzer.domain.ai.tactical.valuation

import com.aember.analyzer.domain.engine.lowercaseCardText
import com.aember.analyzer.domain.engine.CardPattern
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState

/** Lost in the Woods: which creatures are best shuffled away, and whether now is the time. */
class ShuffleValuation(private val context: AiContext) {
    private val library = context.library
    private val traits = context.traits
    private val picks = context.settings.picks

    /** What shuffling one of our creatures away costs (a great Play: effect counts for shuffling it). */
    fun keepOwn(c: InPlayCard): Double =
        context.creatureValue.creatureWorth(c) + 0.3 + c.capturedAmber * 0.5 - replayDiscount(c.cardId)

    /** What shuffling an enemy creature away is worth to us: its worth and captured amber, minus a harmful replay. */
    fun enemyScore(c: InPlayCard): Double {
        val text = library.cardData(c.cardId)?.text.orEmpty()
        val harmful = text.contains("Play:") && ENEMY_PLAY_HARM.containsMatchIn(text.substringAfter("Play:"))
        val harm = if (harmful) picks.shuffleEnemyPlayHarm else 0.0
        return context.creatureValue.creatureWorth(c) + 0.5 + c.capturedAmber * 0.5 - harm
    }

    /**
     * Timing and value (owner): the mandatory friendly picks make it a card to play after cheap creatures (they
     * become the fodder), or first when the board is empty. Returns (adjustment, note).
     */
    fun adjust(game: GameState, player: PlayerState, opponent: PlayerState): Pair<Double, String> {
        fun lowest(keeps: List<Double>) = keeps.sorted().take(2).sum()
        val board = player.creatures.map(::keepOwn)
        val inHand = player.hand.filter { traits.isCreatureOf(it, player.activeHouse, player.deck) }.map(::keepOwnInHand)
        val now = lowest(board)
        val after = lowest(board + inHand)
        val gain = opponent.creatures.map(::enemyScore).sortedDescending().take(2).sum()
        val raw = picks.shuffleWeight * (gain - now + (after - now))
        val adj = raw.coerceIn(-picks.shuffleCap, picks.shuffleCap)
        return adj to "shuffle[gain=${format(gain)} lossNow=${format(now)} lossAfterPlays=${format(after)}]"
    }

    private fun keepOwnInHand(id: String): Double {
        val card = library.cardData(id) ?: return 0.0
        var worth = (card.power ?: 0) * 0.1 + 0.3
        val text = card.text.lowercaseCardText()
        if ("skirmish" in text) worth += 1.0
        if ("hazardous" in text) worth += 1.0
        if ("elusive" in text) worth += 0.5
        if ("taunt" in text) worth += 0.5
        if ("assault" in text) worth += 0.5
        return worth - replayDiscount(id)
    }

    private fun replayDiscount(cardId: String) = if (traits.hasPlayEffect(cardId)) picks.shuffleReplayValue else 0.0

    private companion object {
        val ENEMY_PLAY_HARM =
            CardPattern("capture|steal|destroy|damage|stun|return|archive|lose|exhaust|discard", RegexOption.IGNORE_CASE)
    }
}
