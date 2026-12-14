package com.aember.analyzer.domain.ai.settings

/** House choice. */
data class HouseSettings(
    // House choice reads the situation (key race, enemy board), not only hand counts.
    val houseSituational: Boolean = true,
    // Bonus when the house's ready reapers + amber icons can bring us to a key next turn.
    val houseKeyBonus: Double = 1.0,
    // Weight per expected amber, scaled by how close the key is (amber / key cost).
    val houseAmberWeight: Double = 0.15,
    // Per steal/capture/denial card when the opponent leads the race (x1 when it threatens a key).
    val houseDenialBonus: Double = 0.5,
    // House choice credits "steal all but N" cards with what they would take (weight per amber, capped).
    // The denial count of a house also includes steal/capture/opponent-loses cards written with <A>.
    val houseDenialSymbol: Boolean = true,
    val houseStealAware: Boolean = true,
    val houseStealWeight: Double = 0.3,
    val houseStealCap: Double = 3.0,
    // Per removal card, scaled by how much enemy board worth exceeds ours (capped).
    val houseThreatWeight: Double = 0.2,
    val houseThreatCap: Double = 0.6
)
