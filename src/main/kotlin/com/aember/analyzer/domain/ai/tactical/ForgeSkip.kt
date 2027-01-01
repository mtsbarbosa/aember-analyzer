package com.aember.analyzer.domain.ai.tactical

import com.aember.analyzer.domain.engine.ForgeRules
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.engine.model.PlayerState

/** Whether a card that stops [player] forging would now cost them a key: [extra] more amber would pay for one. */
fun AiContext.blocksOwnForge(game: GameState, player: PlayerState, extra: Int = 0): Boolean =
    player.amber + extra >= ForgeRules.keyCost(library, game, player)
