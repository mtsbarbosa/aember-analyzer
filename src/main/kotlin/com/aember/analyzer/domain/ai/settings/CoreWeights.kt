package com.aember.analyzer.domain.ai.settings

/** Base weights of each kind of action. */
data class CoreWeights(
    val reapWeight: Double = 1.0,
    val fightWeight: Double = 1.0,
    val actionAbilityWeight: Double = 0.8,
    val playCardWeight: Double = 0.7,
    val discardWeight: Double = 0.1,
    val boardControlWeight: Double = 0.5,
    val threatRemovalWeight: Double = 0.6,
    val amberControlThreatWeight: Double = 1.0,
    val forgeUrgencyThreshold: Int = 5,
    val forgeUrgencyBonus: Double = 2.0,
    val secondKeyUrgencyBonus: Double = 1.0
)
