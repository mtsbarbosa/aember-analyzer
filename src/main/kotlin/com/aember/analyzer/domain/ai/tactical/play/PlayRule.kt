package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.dsl.Effect
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CatalogCard

/** The card being weighed. Values several rules need are computed once, when first asked for. */
class PlayContext(
    val context: AiContext,
    val game: GameState,
    val action: PlayCardAction,
    val catalog: CatalogCard,
    /** What a card of this type is worth before any rule. */
    val base: Double
) {
    val player: PlayerState = game.activePlayer()
    val opponent: PlayerState = game.opponent()
    /** The card's id; [action] holds the copy's key. */
    val cardId: String get() = CardKey.id(action.cardId)
    val settings get() = context.settings

    /** Amber needed to forge with this card, when it is a key cheat. */
    val cheatNeed: Int? by lazy { context.keyCheats.keyCheatNeed(cardId, game, player) }
    val playEffect: Effect? by lazy { context.traits.playEffect(cardId) }
}

/**
 * How one rule moves the score of a play. [delta] is added (penalties are negative), [note] goes into the log,
 * [wastesCard] says the play is pointless, which also stops an Alpha card from being played first.
 */
data class Adjustment(val delta: Double, val note: String? = null, val wastesCard: Boolean = false)

/** One heuristic about playing a card; null when it is switched off or does not apply. */
fun interface PlayRule {
    fun evaluate(play: PlayContext): Adjustment?
}
