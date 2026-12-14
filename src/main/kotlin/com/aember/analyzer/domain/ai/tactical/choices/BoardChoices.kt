package com.aember.analyzer.domain.ai.tactical.choices

import com.aember.analyzer.domain.engine.CardPattern
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.ai.tactical.valuation.ShuffleValuation
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.InPlayCard
import com.aember.analyzer.domain.engine.model.PlayerState

/** Which creatures and artifacts in play to shuffle away or archive. */
class BoardChoices(private val context: AiContext, private val shuffle: ShuffleValuation) {
    private val library = context.library

    fun shuffleTargets(
        friendly: List<InPlayCard>,
        enemy: List<InPlayCard>,
        friendlyCount: Int,
        enemyCount: Int
    ): Pair<List<InPlayCard>, List<InPlayCard>>? {
        if (!context.settings.picks.shuffleSmart) return null
        return friendly.sortedBy(shuffle::keepOwn).take(friendlyCount) to
            enemy.sortedByDescending(shuffle::enemyScore).take(enemyCount)
    }

    /** Vezyma Thinkdrone: archive only when replaying (or healing) the card beats losing it from the board. */
    fun archiveFromPlay(game: GameState, player: PlayerState, candidates: List<InPlayCard>): InPlayCard? =
        candidates.map { it to archiveValue(game, player, it) }
            .filter { it.second > 0.0 }.maxByOrNull { it.second }?.first

    private fun archiveValue(game: GameState, player: PlayerState, card: InPlayCard): Double {
        val data = library.cardData(card.cardId) ?: return 0.0
        val capture = PLAY_CAPTURE.groups(data.text)?.get(1)?.toInt()
        val replay = when {
            capture != null -> 0.7 * minOf(capture, game.opponent(player).amber)
            context.traits.hasPlayEffect(card.cardId) -> 1.0
            else -> 0.0
        }
        val heal = if (card.power > 0) 1.5 * card.damage / card.power else 0.0
        return replay + data.amber + heal - lossCost(player, card)
    }

    private fun lossCost(player: PlayerState, card: InPlayCard): Double {
        val usable = !card.exhausted && !card.stun && card.house == player.activeHouse
        return 0.8 + card.capturedAmber + (if (usable) 1.0 else 0.0) +
            (if (library.scriptFor(card.cardId).cardEntersStunned()) 1.0 else 0.0) + 0.8 * card.upgrades.size
    }

    private companion object {
        val PLAY_CAPTURE = CardPattern("""Play:[^.]*Capture (\d+)""")
    }
}
