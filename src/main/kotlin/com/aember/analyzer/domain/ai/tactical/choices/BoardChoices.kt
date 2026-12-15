package com.aember.analyzer.domain.ai.tactical.choices

import com.aember.analyzer.domain.model.CardTag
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

    /**
     * Drummernaut: the creature that gains most from being played again. A Play: ability is worth repeating, unless
     * the card is Alpha (we have already acted this step); captured amber would go to the opponent.
     */
    fun creatureToReturn(player: PlayerState, candidates: List<InPlayCard>): InPlayCard? {
        if (!context.settings.picks.giantReturnSmart) return null
        return candidates.maxByOrNull { returnValue(player, it) }
    }

    private fun returnValue(player: PlayerState, card: InPlayCard): Double {
        val alpha = context.traits.hasKeyword(card.cardId, "alpha")
        val replay = when {
            alpha -> -1.0
            library.cardData(card.cardId)?.tags?.contains(CardTag.PLAY) != true -> 0.0
            card.house == player.activeHouse -> 2.0
            else -> 0.5
        }
        return replay + 0.2 * card.damage - 0.2 * card.power - card.capturedAmber - 0.5 * card.upgrades.size
    }

    /** Vezyma Thinkdrone: archive only when replaying (or healing) the card beats losing it from the board. */
    fun archiveFromPlay(game: GameState, player: PlayerState, candidates: List<InPlayCard>): InPlayCard? =
        candidates.map { it to archiveValue(game, player, it) }
            .filter { it.second > 0.0 }.maxByOrNull { it.second }?.first

    private fun archiveValue(game: GameState, player: PlayerState, card: InPlayCard): Double {
        val data = library.cardData(card.cardId) ?: return 0.0
        val capture = data.tags.amount(CardTag.PLAY_CAPTURE)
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
}
