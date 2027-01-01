package com.aember.analyzer.domain.ai.tactical

import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.action.Action
import com.aember.analyzer.domain.engine.action.DiscardAction
import com.aember.analyzer.domain.engine.action.EndTurnAction
import com.aember.analyzer.domain.engine.action.PlayCardAction
import com.aember.analyzer.domain.engine.dsl.StealAmber
import com.aember.analyzer.domain.engine.model.GameState

/** Alpha and Omega: which play has to go first, and which has to wait. */
class TurnOrderPolicy(context: AiContext) {
    private val library = context.library
    private val traits = context.traits
    private val settings = context.settings
    private val graft = GraftCombo(context)

    /** The best action, except that an Omega play (it ends the step) waits for everything else worth doing. */
    fun pickBest(scored: List<ScoredAction>): ScoredAction {
        val best = scored.maxBy { it.score }
        if (!settings.cards.alphaOmegaOrder || !endsStepAfterPlay(best.action)) return best
        return scored.filter {
            it.action !is EndTurnAction && it.score > 0.0 && !endsStepAfterPlay(it.action) &&
                !sameCard(it.action, best.action)
        }.maxByOrNull { it.score } ?: best
    }

    /**
     * Score change for Alpha cards. [score] is the normal play score, [wasted] that another rule already found
     * the play pointless.
     */
    fun alphaAdjust(game: GameState, cardId: String, score: Double, wasted: Boolean): Double {
        if (!settings.cards.alphaOmegaOrder || game.actionsThisPhase > 0 || !traits.hasKeyword(cardId, "alpha")) return score
        if (CardKey.id(cardId) == "binate-rupture") return binateRupture(game, score)
        if (traits.hasKeyword(cardId, "omega")) return alphaOmegaSteal(game, cardId, score)
        val worthPlaying = !wasted && score > settings.core.discardWeight
        return if (worthPlaying) score + settings.cards.alphaFirstBonus else score
    }

    /** Binate Rupture doubles both pools: only good when ours is bigger and theirs does not reach a forge. */
    private fun binateRupture(game: GameState, score: Double): Double {
        val player = game.activePlayer()
        val opponent = game.opponent()
        val cost = ForgeRules.keyCost(library, game, opponent)
        val gives = opponent.amber < cost && opponent.amber * 2 >= cost
        if (graft.binatePays(game, player)) return score + settings.cards.alphaFirstBonus + 1.0
        return if (player.amber > opponent.amber && !gives) score + settings.cards.alphaFirstBonus else -1.0
    }

    /** A card that is both (Swindle) replaces the turn: only when its steal is worth more than the actions lost. */
    private fun alphaOmegaSteal(game: GameState, cardId: String, score: Double): Double {
        val effect = traits.playEffect(cardId) as? StealAmber ?: return score
        val player = game.activePlayer()
        val opponent = game.opponent()
        val stolen = minOf(effect.amount, opponent.amber)
        val cost = ForgeRules.keyCost(library, game, opponent)
        val denies = opponent.amber >= cost && opponent.amber - stolen < cost
        val house = player.activeHouse
        val reapers = player.creatures.count { it.house == house && !it.exhausted && !it.stun }
        val others = player.hand.count { CardKey.id(it) != CardKey.id(cardId) && library.cardData(it, player.deck)?.house == house }
        // A steal is worth twice its amber (theirs down, ours up).
        return if (denies || stolen * 2 > reapers + others * 0.5) score + settings.cards.alphaFirstBonus else -1.0
    }

    /** An Omega play that can wait (an Alpha one cannot: it is now or not this turn). */
    private fun endsStepAfterPlay(action: Action) = action is PlayCardAction &&
        traits.hasKeyword(action.cardId, "omega") && !traits.hasKeyword(action.cardId, "alpha")

    private fun sameCard(action: Action, play: Action) =
        action is DiscardAction && play is PlayCardAction && action.cardId == play.cardId
}
