package com.aember.analyzer.ai.valuation

import com.aember.analyzer.domain.ai.AISettings
import com.aember.analyzer.domain.ai.tactical.AiContext
import com.aember.analyzer.domain.engine.model.GameState
import com.aember.analyzer.domain.model.House
import com.aember.analyzer.engine.support.CoreCardLibrary
import com.aember.analyzer.engine.support.PlayerSpec
import com.aember.analyzer.engine.support.Scenario
import com.aember.analyzer.engine.support.scenario

internal val library by lazy { CoreCardLibrary.create() }

internal fun context(overrides: String = "") = AiContext(library, AISettings().withOverrides(overrides))

/** A board with the first player to move, having chosen [house]. */
internal fun board(house: House? = null, me: PlayerSpec.() -> Unit, opponent: PlayerSpec.() -> Unit = {}): Scenario =
    scenario {
        player1 { me() }
        player2 { opponent() }
    }.also { it.game.activePlayer().activeHouse = house }

internal val GameState.me get() = activePlayer()
