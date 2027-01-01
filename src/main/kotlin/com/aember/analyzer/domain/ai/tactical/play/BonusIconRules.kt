package com.aember.analyzer.domain.ai.tactical.play

import com.aember.analyzer.domain.ai.tactical.format
import com.aember.analyzer.domain.ai.tactical.mostIconsToRepeat
import com.aember.analyzer.domain.model.CardTag

/** Cards that resolve the next card's bonus icons again (`cards.iconRepeatTiming`). */
internal object BonusIconRules {
    /** Wild Bounty goes before a card with icons. */
    val repeatFirst = PlayRule { play ->
        if (!play.settings.cards.iconRepeatTiming || CardTag.REPEATS_ICONS !in play.catalog.tags) return@PlayRule null
        val icons = mostIconsToRepeat(play.context.library, play.player)
        if (icons == 0) null else Adjustment(0.5 + 0.3 * icons, "repeats $icons icons")
    }

    /** With a repeat waiting, the card with the most icons is the one to play. */
    val repeatedCard = PlayRule { play ->
        val repeats = play.player.nextPlayIconRepeats
        if (!play.settings.cards.iconRepeatTiming || repeats == 0) return@PlayRule null
        val worth = 0.5 * repeats * play.context.library.bonusIcons(play.action.cardId).size
        if (worth == 0.0) null else Adjustment(worth, "icons repeated +${format(worth)}")
    }
}
