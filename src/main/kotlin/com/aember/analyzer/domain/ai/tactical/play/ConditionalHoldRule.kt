package com.aember.analyzer.domain.ai.tactical.play

/** Control cards with an unmet condition are held: the play score drops below ending the turn. */
internal class ConditionalHoldRule : PlayRule {
    override fun evaluate(play: PlayContext): Adjustment? {
        val card = play.context.controlCards.conditionalCard(play.cardId, play.game, play.player)
            ?.takeIf { play.settings.keys.conditionalHold || it.ownSwitch } ?: return null
        val penalty = when {
            !card.useful && card.worthHolding -> play.base + play.settings.keys.conditionalHoldKeep
            !card.useful -> 1.0
            else -> -card.playBonus
        }
        val note = "conditional[${card.note}, useful=${card.useful}]"
        return Adjustment(-penalty, note, wastesCard = penalty > 0)
    }
}
