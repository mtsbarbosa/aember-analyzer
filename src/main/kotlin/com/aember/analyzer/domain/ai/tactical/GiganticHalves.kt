package com.aember.analyzer.domain.ai.tactical

import com.aember.analyzer.domain.engine.model.PlayerState
import com.aember.analyzer.domain.model.CardKey
import com.aember.analyzer.domain.model.Gigantic
import com.aember.analyzer.domain.model.holdsCard

/** Whether [key] is half a gigantic creature whose other half is at hand: held, or archived and picked up later. */
internal fun completesGigantic(player: PlayerState, key: String): Boolean {
    val id = CardKey.id(key)
    if (!Gigantic.isHalf(id)) return false
    val other = Gigantic.otherHalf(id)
    return player.hand.holdsCard(other) || player.archives.holdsCard(other)
}
