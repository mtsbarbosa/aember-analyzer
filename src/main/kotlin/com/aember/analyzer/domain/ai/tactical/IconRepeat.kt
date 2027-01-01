package com.aember.analyzer.domain.ai.tactical

import com.aember.analyzer.domain.engine.CardLibrary
import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardTag

/** The most bonus icons on a card of the active house in hand: what a "resolve the icons again" effect can double. */
internal fun mostIconsToRepeat(library: CardLibrary, player: PlayerState): Int = player.hand.maxOfOrNull { key ->
    val card = library.cardData(key, player.deck)
    if (card == null || card.house != player.activeHouse || CardTag.REPEATS_ICONS in card.tags) 0
    else library.bonusIcons(key).size
} ?: 0
